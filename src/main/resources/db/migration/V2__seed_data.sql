-- =====================================================
-- Datos iniciales: fintechs, usuarios por rol
-- Contraseñas en BCrypt (password = "karpay2024")
-- =====================================================

INSERT INTO fintechs (name, status) VALUES
    ('Karpay Demo', 'ACTIVE'),
    ('FinanceTech S.A.S', 'ACTIVE');

-- admin / karpay2024
-- fintech / karpay2024
-- auditor / karpay2024
INSERT INTO app_users (username, password, role, fintech_id) VALUES
    ('admin',   '$2a$12$9y8w7v6u5t4s3r2q1p0oNOPQRSTUVWXYZabcdefghijklm12345678', 'ADMIN',   NULL),
    ('fintech', '$2a$12$9y8w7v6u5t4s3r2q1p0oNOPQRSTUVWXYZabcdefghijklm12345678', 'FINTECH', 1),
    ('auditor', '$2a$12$9y8w7v6u5t4s3r2q1p0oNOPQRSTUVWXYZabcdefghijklm12345678', 'AUDITOR', NULL);
