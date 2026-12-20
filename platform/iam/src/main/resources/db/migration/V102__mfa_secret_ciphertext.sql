-- MFA 动态口令种子改为 AES-256-GCM 密文存储（格式 enc:v1:<base64(iv||ciphertext)>）。
-- 原 VARCHAR(64) 仅够存放 Base32 明文；密文约 87 字符，统一扩到 256 留出算法/版本升级余量。
-- 历史明文记录无需回填：TotpSecretCipher 对无 enc:v1: 前缀的值按原样读取，下次绑定/重置时自动加密。

ALTER TABLE mfa_credential ALTER COLUMN secret SET DATA TYPE VARCHAR(256);
