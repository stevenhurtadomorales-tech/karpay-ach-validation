-- =====================================================
-- Karpay ACH Validation - Schema inicial
-- =====================================================

-- Fintechs registradas en la plataforma
CREATE TABLE fintechs (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_fintech_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED')),
    CONSTRAINT uq_fintech_name UNIQUE (name)
);

-- Clientes de las fintechs
CREATE TABLE customers (
    id              BIGSERIAL    PRIMARY KEY,
    document_type   VARCHAR(20)  NOT NULL,
    document_number VARCHAR(20)  NOT NULL,
    name            VARCHAR(200) NOT NULL,
    email           VARCHAR(100) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_doc_type CHECK (document_type IN ('CC', 'CE', 'NIT', 'PASSPORT', 'TI')),
    CONSTRAINT uq_customer_document UNIQUE (document_type, document_number)
);

-- Cuentas bancarias registradas
CREATE TABLE bank_accounts (
    id              BIGSERIAL   PRIMARY KEY,
    customer_id     BIGINT      NOT NULL,
    bank_code       VARCHAR(10) NOT NULL,
    account_type    VARCHAR(20) NOT NULL,
    account_number  VARCHAR(30) NOT NULL,
    status          VARCHAR(30) NOT NULL DEFAULT 'PENDING_VALIDATION',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_bank_account_customer FOREIGN KEY (customer_id) REFERENCES customers(id),
    CONSTRAINT chk_account_type CHECK (account_type IN ('SAVINGS', 'CHECKING')),
    CONSTRAINT chk_account_status CHECK (status IN ('PENDING_VALIDATION', 'VALIDATING', 'VALIDATED', 'REJECTED', 'ACTIVE', 'INACTIVE')),
    -- Unicidad real de cuenta bancaria: mismo banco + mismo número
    CONSTRAINT uq_bank_account UNIQUE (bank_code, account_number)
);

-- Validaciones ACH
CREATE TABLE validations (
    id              BIGSERIAL    PRIMARY KEY,
    account_id      BIGINT       NOT NULL,
    request_id      VARCHAR(36)  NOT NULL,  -- UUID idempotency key
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    ach_reference   VARCHAR(50),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ,
    CONSTRAINT fk_validation_account FOREIGN KEY (account_id) REFERENCES bank_accounts(id),
    CONSTRAINT chk_validation_status CHECK (status IN ('PENDING', 'PROCESSING', 'APPROVED', 'REJECTED', 'FAILED')),
    CONSTRAINT uq_validation_request_id UNIQUE (request_id),
    CONSTRAINT uq_validation_ach_reference UNIQUE (ach_reference)
);

-- Log de auditoría (trazabilidad completa)
CREATE TABLE audit_logs (
    id              BIGSERIAL    PRIMARY KEY,
    entity_type     VARCHAR(50)  NOT NULL,
    entity_id       BIGINT       NOT NULL,
    action          VARCHAR(50)  NOT NULL,
    old_value       TEXT,
    new_value       TEXT,
    performed_by    VARCHAR(100),
    ip_address      VARCHAR(45),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Usuarios del sistema (para autenticación JWT)
CREATE TABLE app_users (
    id          BIGSERIAL    PRIMARY KEY,
    username    VARCHAR(100) NOT NULL,
    password    VARCHAR(255) NOT NULL,  -- BCrypt hash
    role        VARCHAR(20)  NOT NULL,
    enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    fintech_id  BIGINT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_user_role CHECK (role IN ('ADMIN', 'FINTECH', 'AUDITOR')),
    CONSTRAINT uq_username UNIQUE (username),
    CONSTRAINT fk_user_fintech FOREIGN KEY (fintech_id) REFERENCES fintechs(id)
);

-- =====================================================
-- Índices para rendimiento
-- =====================================================

CREATE INDEX idx_validations_account_id ON validations(account_id);
CREATE INDEX idx_validations_status ON validations(status);
CREATE INDEX idx_validations_ach_reference ON validations(ach_reference);
CREATE INDEX idx_validations_created_at ON validations(created_at DESC);

CREATE INDEX idx_bank_accounts_customer_id ON bank_accounts(customer_id);
CREATE INDEX idx_bank_accounts_status ON bank_accounts(status);

CREATE INDEX idx_customers_document ON customers(document_number);

CREATE INDEX idx_audit_logs_entity ON audit_logs(entity_type, entity_id);
CREATE INDEX idx_audit_logs_created_at ON audit_logs(created_at DESC);
