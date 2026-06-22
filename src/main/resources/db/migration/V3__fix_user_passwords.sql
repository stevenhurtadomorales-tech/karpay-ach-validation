-- Corrección de contraseñas: reemplaza los hashes BCrypt de placeholder
-- por hashes válidos generados con BCryptPasswordEncoder(strength=12)
-- Contraseña: karpay2024

UPDATE app_users SET password = '$2a$12$ylfhGX8.hB59scGvHXSbXO.2LQHJ0jqayAJTWVAdKReyW1xX.ozES' WHERE username = 'admin';
UPDATE app_users SET password = '$2a$12$HGWPrcJfErXSyVDNrRwGoeRAXtzVS714kcWjZh7z8Ps91tW4sxBRa' WHERE username = 'fintech';
UPDATE app_users SET password = '$2a$12$XKTTgmTsid6AjfOXj85b7OtS8YaoteyuzwqOTaFWbxlGYTHfGz2iK' WHERE username = 'auditor';
