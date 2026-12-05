-- COL-19：孤儿图片人工确认状态，仅为标记，不触发物理删除。
ALTER TABLE collab_doc_image DROP CONSTRAINT IF EXISTS ck_doc_image_status;
ALTER TABLE collab_doc_image ADD CONSTRAINT ck_doc_image_status
    CHECK (status IN ('AVAILABLE', 'DELETED', 'ORPHAN_CONFIRMED'));
