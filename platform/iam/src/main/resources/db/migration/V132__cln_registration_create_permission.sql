-- 挂号建单权限码对齐（P3 回归：挂号员登录后仍 403，无法建单）。
-- 现状：ClnRegistrationController#register 要求 cln:registration:create / cln:registration:self，
-- 而 V125 与 healthcare/roles.yaml 只下发 cln:registration:write，导致挂号员前端按钮可见、
-- 提交必然 403。按「写权限即建单权限」对齐，补发 create 权限；self 仍保留给患者自助渠道。
INSERT INTO role_permission (role, permission) VALUES
 ('CLN_REGISTRATION_CLERK', 'cln:registration:create');
