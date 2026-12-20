-- 审计表只追加保护（等保三级：审计记录不可被删除、修改或覆盖）
-- 说明：
--   1) 应用层只做 INSERT，本迁移用触发器阻断 UPDATE/DELETE/TRUNCATE，属“最后一道闸”；
--   2) 表所有者与 DBA 同样受触发器约束（FORCE RLS 之外的第二层保护）；
--   3) 归档/清理必须由受控流程在维护窗口临时禁用触发器并留痕，禁止业务账号执行；
--   4) 本文件位于 db/postgresql，仅 PostgreSQL profile 执行，H2 本地测试不受影响。

CREATE OR REPLACE FUNCTION fl_audit_event_append_only()
    RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'audit_event 为只追加表，禁止 % 操作（等保三级审计完整性要求）', TG_OP
        USING ERRCODE = 'insufficient_privilege',
              HINT = '如需归档，请使用受控维护流程并记录审批单号';
END;
$$;

DROP TRIGGER IF EXISTS trg_audit_event_no_update_delete ON audit_event;
CREATE TRIGGER trg_audit_event_no_update_delete
    BEFORE UPDATE OR DELETE ON audit_event
    FOR EACH ROW
    EXECUTE FUNCTION fl_audit_event_append_only();

DROP TRIGGER IF EXISTS trg_audit_event_no_truncate ON audit_event;
CREATE TRIGGER trg_audit_event_no_truncate
    BEFORE TRUNCATE ON audit_event
    FOR EACH STATEMENT
    EXECUTE FUNCTION fl_audit_event_append_only();

REVOKE UPDATE, DELETE, TRUNCATE ON audit_event FROM PUBLIC;

COMMENT ON TABLE audit_event IS
    '安全审计事件（只追加）。禁止 UPDATE/DELETE/TRUNCATE；保留期不少于 180 天。';
COMMENT ON COLUMN audit_event.request_id IS
    '请求追踪号，与网关注入的 X-FL-Request-Id 一致，用于跨服务关联。';
