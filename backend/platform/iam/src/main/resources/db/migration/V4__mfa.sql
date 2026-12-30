CREATE TABLE mfa_credential (
    user_id        VARCHAR(32)  PRIMARY KEY,
    secret         VARCHAR(64)  NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    recovery_codes VARCHAR(2000),
    created_at     TIMESTAMP    NOT NULL,
    activated_at   TIMESTAMP,
    last_used_at   TIMESTAMP
);
