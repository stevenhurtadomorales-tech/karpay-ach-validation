# Karpay ACH Validation

Sistema de validación de cuentas bancarias ACH para fintechs. Verifica que una cuenta exista y esté activa antes de procesar transacciones.

---

## Arquitectura

```
┌──────────────────────────────────────────────────────────────────────┐
│                         karpay-validation-api  :8080                 │
│  REST API · JWT Security · PostgreSQL · Redis · Kafka Producer       │
└────────────────────────────┬─────────────────────────────────────────┘
                             │  Kafka: ach.validation.created
                             ▼
┌──────────────────────────────────────────────────────────────────────┐
│                         karpay-ach-processor  :8081                  │
│  Kafka Consumer · Resilience4j (Circuit Breaker + Retry)             │
└────────────────────────────┬─────────────────────────────────────────┘
                             │  HTTP POST /ach/validate
                             ▼
┌──────────────────────────────────────────────────────────────────────┐
│                         karpay-ach-mock  :8082                       │
│  Simulador del banco/red ACH — solo para desarrollo y pruebas        │
└──────────────────────────────────────────────────────────────────────┘
```

---

## Requisitos

| Herramienta | Versión mínima |
|---|---|
| Docker Desktop | 4.x |
| Java | 17 (solo para desarrollo local) |
| Maven | 3.9 (solo para desarrollo local) |

---

## Levantar el entorno completo

```bash
# Desde la carpeta karpay-ach-validation
docker compose -p karpay-ach-validation up -d
```

Servicios que se levantan:

| Contenedor | Puerto | Descripción |
|---|---|---|
| karpay-postgres | 5432 | Base de datos PostgreSQL |
| karpay-redis | 6379 | Cache e idempotencia |
| karpay-zookeeper | — | Coordinación de Kafka |
| karpay-kafka | 9092 | Broker de mensajes |
| karpay-ach-mock | 8082 | Simulador del banco ACH |
| karpay-ach-processor | 8081 | Procesador de eventos ACH |
| karpay-validation-api | 8080 | API principal |

```bash
# Ver estado de los contenedores
docker compose -p karpay-ach-validation ps

# Ver logs de un servicio
docker compose -p karpay-ach-validation logs -f karpay-validation-api
docker compose -p karpay-ach-validation logs -f karpay-ach-processor

# Detener todo
docker compose -p karpay-ach-validation down
```

---

## Swagger UI

Con el API corriendo, la documentación interactiva está disponible en:

```
http://localhost:8080/swagger-ui.html
```

Para usar los endpoints protegidos en Swagger:
1. Obtener token con `POST /api/v1/auth/login`
2. Copiar el `accessToken` de la respuesta
3. Click en **Authorize** (candado arriba a la derecha)
4. Pegar: `Bearer <tu_token_aquí>`

---

## Usuarios de prueba

Todos tienen la misma contraseña: **`karpay2024`**

| Usuario | Rol | Permisos |
|---|---|---|
| `admin` | ADMIN | Crear validaciones, consultar, todo |
| `fintech` | FINTECH | Crear validaciones, consultar |
| `auditor` | AUDITOR | Solo consultar (solo lectura) |

---

## Endpoints

### Base URL
```
http://localhost:8080
```

---

### 1. Autenticación

#### `POST /api/v1/auth/login`

Obtiene el token JWT para usar los demás endpoints.

**Request:**
```json
{
  "username": "admin",
  "password": "karpay2024"
}
```

**Response `200 OK`:**
```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhZG1pbiIs...",
  "tokenType": "Bearer",
  "expiresIn": 86400,
  "username": "admin",
  "role": "ADMIN"
}
```

**cURL:**
```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username": "admin", "password": "karpay2024"}'
```

---

### 2. Crear validación ACH

#### `POST /api/v1/validations`

Inicia el proceso de validación de una cuenta bancaria. Responde inmediatamente con estado `PENDING` — el resultado final llega de forma asíncrona vía webhook.

**Roles permitidos:** `ADMIN`, `FINTECH`

**Headers:**
```
Authorization: Bearer <token>
Content-Type: application/json
```

**Request:**
```json
{
  "customerDocument": "12345678",
  "bankCode": "007",
  "accountType": "SAVINGS",
  "accountNumber": "1234567890"
}
```

| Campo | Tipo | Validación | Descripción |
|---|---|---|---|
| `customerDocument` | string | 5-20 dígitos | Número de documento del cliente |
| `bankCode` | string | 3-10 caracteres | Código del banco (ej: 007 = Bancolombia) |
| `accountType` | enum | `SAVINGS` \| `CHECKING` | Tipo de cuenta |
| `accountNumber` | string | 5-30 dígitos | Número de cuenta bancaria |

**Response `201 Created`:**
```json
{
  "validationId": "42",
  "status": "PENDING",
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "createdAt": "2026-06-22T17:30:00.000-05:00"
}
```

**Response `409 Conflict`** (ya existe validación activa para esa cuenta):
```json
{
  "status": 409,
  "error": "Conflict",
  "message": "Ya existe una validación activa para esta cuenta. ID: 38",
  "path": "/api/v1/validations",
  "timestamp": "2026-06-22T17:30:00.000-05:00"
}
```

**Response `400 Bad Request`** (campos inválidos):
```json
{
  "status": 400,
  "error": "Validation Failed",
  "message": "Uno o más campos tienen errores de validación",
  "path": "/api/v1/validations",
  "timestamp": "2026-06-22T17:30:00.000-05:00",
  "fieldErrors": [
    {
      "field": "accountNumber",
      "message": "El número de cuenta solo debe contener números"
    }
  ]
}
```

**cURL:**
```bash
# 1. Obtener token
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"fintech","password":"karpay2024"}' | \
  grep -o '"accessToken":"[^"]*"' | cut -d'"' -f4)

# 2. Crear validación
curl -X POST http://localhost:8080/api/v1/validations \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "customerDocument": "12345678",
    "bankCode": "007",
    "accountType": "SAVINGS",
    "accountNumber": "1234567890"
  }'
```

---

### 3. Consultar estado de validación

#### `GET /api/v1/validations/{id}`

Consulta el estado actual de una validación. Usar este endpoint ~4 segundos después de crearla para ver el resultado.

**Roles permitidos:** `ADMIN`, `FINTECH`, `AUDITOR`

**Response `200 OK`** (cuando está procesando):
```json
{
  "validationId": "42",
  "status": "PROCESSING",
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "achReference": "ACH-7B3F9D2E1A4C",
  "createdAt": "2026-06-22T17:30:00.000-05:00",
  "updatedAt": "2026-06-22T17:30:01.500-05:00"
}
```

**Response `200 OK`** (cuando terminó):
```json
{
  "validationId": "42",
  "status": "APPROVED",
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "achReference": "ACH-7B3F9D2E1A4C",
  "createdAt": "2026-06-22T17:30:00.000-05:00",
  "updatedAt": "2026-06-22T17:30:04.200-05:00"
}
```

**Estados posibles:**

| Estado | Significado |
|---|---|
| `PENDING` | Recién creada, esperando que el processor la envíe al ACH |
| `PROCESSING` | El ACH recibió la solicitud y está procesando |
| `APPROVED` | La cuenta bancaria fue verificada exitosamente |
| `REJECTED` | La cuenta no pudo ser verificada |
| `FAILED` | Error técnico (ACH no disponible, circuit breaker abierto) |

**cURL:**
```bash
curl -X GET http://localhost:8080/api/v1/validations/42 \
  -H "Authorization: Bearer $TOKEN"
```

---

### 4. Webhook ACH (recepción de resultado)

#### `POST /api/v1/webhooks/ach`

Endpoint que llama el sistema ACH (o el mock en desarrollo) cuando termina de procesar la validación. No requiere autenticación JWT.

> En desarrollo, el `karpay-ach-mock` llama este endpoint automáticamente ~3 segundos después de recibir la solicitud.

**Request:**
```json
{
  "reference": "ACH-7B3F9D2E1A4C",
  "status": "APPROVED",
  "message": "Cuenta bancaria verificada correctamente"
}
```

| Campo | Tipo | Valores aceptados |
|---|---|---|
| `reference` | string | Referencia ACH asignada en `POST /ach/validate` |
| `status` | string | `APPROVED`, `VALIDATED`, `SUCCESS`, `REJECTED`, `FAILED`, `ERROR` |
| `message` | string | Opcional, mensaje descriptivo |

**Response `200 OK`:**
```json
{
  "message": "Webhook procesado exitosamente",
  "reference": "ACH-7B3F9D2E1A4C",
  "newStatus": "APPROVED"
}
```

**cURL (simular webhook manualmente):**
```bash
curl -X POST http://localhost:8080/api/v1/webhooks/ach \
  -H "Content-Type: application/json" \
  -d '{
    "reference": "ACH-7B3F9D2E1A4C",
    "status": "APPROVED",
    "message": "Verificación exitosa"
  }'
```

---

### 5. Endpoint interno (procesador → API)

#### `PUT /internal/validations/{id}/submission`

Usado exclusivamente por `karpay-ach-processor` para notificar el resultado de la llamada al ACH. No está destinado a consumidores externos.

**Request:**
```json
{
  "achReference": "ACH-7B3F9D2E1A4C",
  "status": "PROCESSING",
  "errorMessage": null
}
```

**Response `204 No Content`**

---

## Flujo completo

```mermaid
sequenceDiagram
    actor C as Integrador
    participant A as validation-api :8080
    participant K as Kafka
    participant P as ach-processor :8081
    participant M as ach-mock :8082

    C->>A: POST /api/v1/validations
    A->>A: Guarda en BD (PENDING)
    A->>K: Publica ach.validation.created
    A-->>C: 201 Created {validationId, status: PENDING}

    Note over K,P: Procesamiento asíncrono

    K->>P: Consume ach.validation.created
    P->>M: POST /ach/validate
    M-->>P: {reference: ACH-XYZ, status: PROCESSING}
    P->>A: PUT /internal/validations/{id}/submission
    A->>A: Actualiza BD → PROCESSING

    Note over M,A: ~3 segundos después

    M->>A: POST /api/v1/webhooks/ach {status: APPROVED}
    A->>A: Actualiza BD → APPROVED

    C->>A: GET /api/v1/validations/{id}
    A-->>C: {status: APPROVED, achReference: ACH-XYZ}
```

---

## Guía de prueba paso a paso

### Flujo normal (cuenta aprobada)

```bash
# Paso 1 — Autenticarse y guardar el token
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"fintech","password":"karpay2024"}' | \
  python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")

echo "Token obtenido: ${TOKEN:0:50}..."

# Paso 2 — Crear la validación
VALIDATION=$(curl -s -X POST http://localhost:8080/api/v1/validations \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "customerDocument": "12345678",
    "bankCode": "007",
    "accountType": "SAVINGS",
    "accountNumber": "1234567890"
  }')

echo "Validación creada: $VALIDATION"

# Extraer el ID
ID=$(echo $VALIDATION | python3 -c "import sys,json; print(json.load(sys.stdin)['validationId'])")

# Paso 3 — Consultar estado inicial (debería ser PENDING o PROCESSING)
echo "Estado inmediato:"
curl -s http://localhost:8080/api/v1/validations/$ID \
  -H "Authorization: Bearer $TOKEN" | python3 -m json.tool

# Paso 4 — Esperar 5 segundos y consultar resultado final
sleep 5
echo "Estado final:"
curl -s http://localhost:8080/api/v1/validations/$ID \
  -H "Authorization: Bearer $TOKEN" | python3 -m json.tool
```

### Probar idempotencia

```bash
# Enviar la misma solicitud dos veces — la segunda debe devolver 409
curl -s -X POST http://localhost:8080/api/v1/validations \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "customerDocument": "12345678",
    "bankCode": "007",
    "accountType": "SAVINGS",
    "accountNumber": "1234567890"
  }' | python3 -m json.tool
```

### Probar validación de campos

```bash
# Debe devolver 400 con fieldErrors
curl -s -X POST http://localhost:8080/api/v1/validations \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "customerDocument": "123",
    "bankCode": "007",
    "accountType": "SAVINGS",
    "accountNumber": "cuenta-con-letras"
  }' | python3 -m json.tool
```

### Probar control de acceso

```bash
# Auditor NO puede crear validaciones — debe devolver 403
AUDITOR_TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"auditor","password":"karpay2024"}' | \
  python3 -c "import sys,json; print(json.load(sys.stdin)['accessToken'])")

curl -s -X POST http://localhost:8080/api/v1/validations \
  -H "Authorization: Bearer $AUDITOR_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "customerDocument": "12345678",
    "bankCode": "007",
    "accountType": "SAVINGS",
    "accountNumber": "9999999999"
  }' | python3 -m json.tool
```

### Simular webhook manualmente

```bash
# Útil para probar el webhook sin esperar el mock
curl -X POST http://localhost:8080/api/v1/webhooks/ach \
  -H "Content-Type: application/json" \
  -d '{
    "reference": "ACH-7B3F9D2E1A4C",
    "status": "APPROVED",
    "message": "Prueba manual"
  }'
```

---

## Health checks

```bash
# API principal
curl http://localhost:8080/actuator/health

# Processor
curl http://localhost:8081/actuator/health

# Mock
curl http://localhost:8082/actuator/health

# Circuit breaker del processor
curl http://localhost:8081/actuator/circuitbreakers
```

---

## Variables de entorno

### karpay-validation-api

| Variable | Valor por defecto | Descripción |
|---|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/karpay_ach` | URL de PostgreSQL |
| `SPRING_DATASOURCE_USERNAME` | `karpay` | Usuario de BD |
| `SPRING_DATASOURCE_PASSWORD` | `karpay123` | Contraseña de BD |
| `SPRING_DATA_REDIS_HOST` | `localhost` | Host de Redis |
| `SPRING_DATA_REDIS_PASSWORD` | `redis123` | Contraseña de Redis |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Bootstrap servers de Kafka |

### karpay-ach-processor

| Variable | Valor por defecto | Descripción |
|---|---|---|
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Bootstrap servers de Kafka |
| `ACH_BASE_URL` | `http://localhost:8082` | URL del servicio ACH (o mock) |
| `ACH_CALLBACK_URL` | `http://localhost:8080/api/v1/webhooks/ach` | URL del webhook para el callback |
| `VALIDATION_API_BASE_URL` | `http://localhost:8080` | URL interna del API de validación |

### karpay-ach-mock

| Variable | Valor por defecto | Descripción |
|---|---|---|
| `MOCK_CALLBACK_DELAY_MS` | `3000` | Tiempo en ms antes de enviar el webhook |
| `MOCK_APPROVAL_RATE` | `0.85` | Probabilidad de aprobación (0.0 a 1.0) |

---

## Estructura del proyecto

```
karpay-ach-validation/          ← API principal
├── docker-compose.yml          ← Orquesta los 3 servicios
├── Dockerfile
└── src/main/java/com/karpay/ach/
    ├── controller/             ← REST endpoints
    ├── service/                ← Lógica de negocio
    │   └── kafka/              ← Kafka producer
    ├── entity/                 ← Entidades JPA
    ├── repository/             ← Spring Data JPA
    ├── security/               ← JWT filter y provider
    ├── config/                 ← Kafka, Redis, Security
    └── dto/                    ← Request/Response objects

karpay-ach-processor/           ← Procesador de eventos
└── src/main/java/com/karpay/processor/
    ├── kafka/                  ← Kafka consumer
    ├── service/                ← AchClientService (Resilience4j)
    ├── client/                 ← ValidationApiClient (REST)
    └── config/                 ← Kafka, WebClient

karpay-ach-mock/                ← Simulador del banco ACH
└── src/main/java/com/karpay/mock/
    ├── controller/             ← POST /ach/validate
    └── service/                ← Callback asíncrono al webhook
```

---

## Errores comunes

| Error | Causa probable | Solución |
|---|---|---|
| `401 Unauthorized` | Token no enviado o expirado | Hacer login de nuevo con `/api/v1/auth/login` |
| `403 Forbidden` | El rol no tiene permiso | Usar `admin` o `fintech` para crear; `auditor` solo puede consultar |
| `409 Conflict` | Ya existe una validación activa | Esperar a que termine la actual o consultar el ID existente en el mensaje de error |
| Validación queda en `PENDING` | El processor no está corriendo | Verificar `docker compose ps` y logs del processor |
| Validación queda en `PROCESSING` | El mock no está enviando el webhook | Verificar logs del mock o enviar webhook manualmente |
