package com.fenglin.collab.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

/**
 * 文档域 Mapper。正文仅以密文落库，检索使用标题与标签，禁止对密文做唯一索引。
 */
@Mapper
public interface DocMapper {

    /**
     * 文档全文检索条件：正文为密文不可检索，仅对标题与标签建立 simple 词典 tsvector。
     * ILIKE 作为子串兜底，保持中文短语的部分匹配能力。
     */
    String SEARCH_FILTER = """
              AND (CAST(#{keyword,jdbcType=VARCHAR} AS varchar) IS NULL
                   OR to_tsvector('simple',
                        coalesce(d.title, '') || ' ' || coalesce(array_to_string(d.tags, ' '), ''))
                      @@ plainto_tsquery('simple', #{keyword})
                   OR d.title ILIKE '%' || #{keyword} || '%')
            """;

    @Insert("""
            INSERT INTO collab_document
                (id, tenant_id, title, doc_type, owner_id, folder_id, content_cipher, content_hash,
                 current_version, secret_level, share_scope, status, created_by)
            VALUES (CAST(#{id} AS uuid), #{tenantId}, #{title}, #{docType}, #{ownerId},
                    CAST(#{folderId,jdbcType=VARCHAR} AS uuid), #{contentCipher,jdbcType=VARCHAR},
                    #{contentHash,jdbcType=VARCHAR}, 1, #{secretLevel}, 'PRIVATE', 'DRAFT', #{ownerId})
            """)
    void insertDocument(@Param("id") String id, @Param("tenantId") long tenantId, @Param("title") String title,
                        @Param("docType") String docType, @Param("ownerId") long ownerId,
                        @Param("folderId") String folderId, @Param("contentCipher") String contentCipher,
                        @Param("contentHash") String contentHash, @Param("secretLevel") String secretLevel);

    @Select("""
            SELECT id AS "docId", title AS "title", doc_type AS "docType", content_format AS "contentFormat",
                   owner_id AS "ownerId", content_cipher AS "contentCipher", current_version AS "currentVersion",
                   secret_level AS "secretLevel", watermark_enabled AS "watermarkEnabled",
                   share_scope AS "shareScope", link_token AS "linkToken", folder_id AS "folderId",
                   (EXTRACT(EPOCH FROM link_expire_at) * 1000)::bigint AS "linkExpireAt",
                   status AS "status", version AS "version",
                   (EXTRACT(EPOCH FROM updated_at) * 1000)::bigint AS "updatedAt"
            FROM collab_document
            WHERE tenant_id = #{tenantId} AND id = CAST(#{docId} AS uuid) AND deleted = 0
            """)
    Map<String, Object> findDocument(@Param("tenantId") long tenantId, @Param("docId") String docId);

    @Select("""
            SELECT id AS "docId", content_cipher AS "contentCipher", content_format AS "contentFormat",
                   current_version AS "currentVersion", version AS "version"
            FROM collab_document
            WHERE tenant_id = #{tenantId} AND id = CAST(#{docId} AS uuid) AND deleted = 0
            FOR UPDATE
            """)
    Map<String, Object> lockDocument(@Param("tenantId") long tenantId, @Param("docId") String docId);

    @Select("""
            SELECT d.id AS "docId", d.title AS "title", d.doc_type AS "docType",
                   d.content_format AS "contentFormat", d.owner_id AS "ownerId",
                   d.current_version AS "currentVersion", d.secret_level AS "secretLevel",
                   d.share_scope AS "shareScope", d.status AS "status", CAST(d.folder_id AS varchar) AS "folderId",
                   (EXTRACT(EPOCH FROM d.updated_at) * 1000)::bigint AS "updatedAt"
            FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.deleted = 0
            """ + SEARCH_FILTER + """
              AND (d.owner_id = #{userId}
                   OR d.share_scope <> 'PRIVATE'
                   OR EXISTS (SELECT 1 FROM collab_document_collaborator c
                              WHERE c.tenant_id = d.tenant_id AND c.document_id = d.id
                                AND c.subject_type = 'USER' AND c.subject_id = #{userId} AND c.deleted = 0))
            ORDER BY d.updated_at DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<Map<String, Object>> listDocuments(@Param("tenantId") long tenantId, @Param("userId") long userId,
                                            @Param("keyword") String keyword, @Param("offset") int offset,
                                            @Param("size") int size);

    // ---------- COL-07 文档目录 ----------

    @Select("""
            SELECT f.id AS "folderId", f.parent_id AS "parentId", f.name AS "name", f.sort_no AS "sortNo",
                   (SELECT count(1) FROM collab_document d
                     WHERE d.tenant_id = f.tenant_id AND d.folder_id = f.uuid AND d.deleted = 0) AS "docCount"
            FROM collab_doc_folder f
            WHERE f.tenant_id = #{tenantId} AND f.owner_id = #{ownerId} AND f.deleted = 0
            ORDER BY f.sort_no, f.name
            """)
    List<Map<String, Object>> listFolders(@Param("tenantId") long tenantId, @Param("ownerId") long ownerId);

    @Select("""
            SELECT id AS "folderId", name AS "name", parent_id AS "parentId"
            FROM collab_doc_folder
            WHERE tenant_id = #{tenantId} AND owner_id = #{ownerId}
              AND id = #{folderId} AND deleted = 0
            """)
    Map<String, Object> findFolder(@Param("tenantId") long tenantId, @Param("ownerId") long ownerId,
                                   @Param("folderId") long folderId);

    @Select("""
            SELECT count(1) FROM collab_doc_folder
            WHERE tenant_id = #{tenantId} AND owner_id = #{ownerId}
              AND parent_id = (SELECT uuid FROM collab_doc_folder WHERE id = #{folderId})
              AND deleted = 0
            """)
    long countChildFolders(@Param("tenantId") long tenantId, @Param("ownerId") long ownerId,
                           @Param("folderId") long folderId);

    @Select("""
            SELECT count(1) FROM collab_document d
            JOIN collab_doc_folder f ON f.uuid = d.folder_id
            WHERE f.tenant_id = #{tenantId} AND f.owner_id = #{ownerId}
              AND f.id = #{folderId} AND d.deleted = 0
            """)
    long countFolderDocs(@Param("tenantId") long tenantId, @Param("ownerId") long ownerId,
                         @Param("folderId") long folderId);

    @Insert("""
            INSERT INTO collab_doc_folder (id, tenant_id, parent_id, name, sort_no, owner_id, created_by)
            VALUES (#{id}, #{tenantId}, CAST(#{parentId,jdbcType=VARCHAR} AS uuid), #{name}, #{sortNo},
                    #{ownerId}, #{ownerId})
            """)
    void insertFolder(@Param("id") long id, @Param("tenantId") long tenantId,
                      @Param("parentId") String parentId, @Param("name") String name,
                      @Param("sortNo") int sortNo, @Param("ownerId") long ownerId);

    @Update("""
            UPDATE collab_doc_folder SET name = #{name}, updated_by = #{ownerId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND owner_id = #{ownerId}
              AND id = #{folderId} AND deleted = 0
            """)
    int renameFolder(@Param("tenantId") long tenantId, @Param("ownerId") long ownerId,
                     @Param("folderId") long folderId, @Param("name") String name);

    @Update("""
            UPDATE collab_doc_folder SET deleted = 1, updated_by = #{ownerId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND owner_id = #{ownerId}
              AND id = #{folderId} AND deleted = 0
            """)
    int deleteFolder(@Param("tenantId") long tenantId, @Param("ownerId") long ownerId,
                     @Param("folderId") long folderId);

    @Update("""
            UPDATE collab_document SET folder_id = (SELECT uuid FROM collab_doc_folder
                                                    WHERE tenant_id = #{tenantId} AND owner_id = #{ownerId}
                                                      AND id = #{folderId} AND deleted = 0),
                   updated_by = #{ownerId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND owner_id = #{ownerId}
              AND id = CAST(#{docId} AS uuid) AND deleted = 0
            """)
    int moveDocToFolder(@Param("tenantId") long tenantId, @Param("ownerId") long ownerId,
                        @Param("folderId") long folderId, @Param("docId") String docId);

    @Update("""
            UPDATE collab_document SET folder_id = NULL, updated_by = #{ownerId}, version = version + 1
            WHERE tenant_id = #{tenantId} AND owner_id = #{ownerId}
              AND id = CAST(#{docId} AS uuid) AND deleted = 0
            """)
    int clearDocFolder(@Param("tenantId") long tenantId, @Param("ownerId") long ownerId,
                       @Param("docId") String docId);

    @Select("""
            SELECT count(1)
            FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.deleted = 0
            """ + SEARCH_FILTER + """
              AND (d.owner_id = #{userId}
                   OR d.share_scope <> 'PRIVATE'
                   OR EXISTS (SELECT 1 FROM collab_document_collaborator c
                              WHERE c.tenant_id = d.tenant_id AND c.document_id = d.id
                                AND c.subject_type = 'USER' AND c.subject_id = #{userId} AND c.deleted = 0))
            """)
    long countDocuments(@Param("tenantId") long tenantId, @Param("userId") long userId,
                        @Param("keyword") String keyword);

    /**
     * OPEN-06 二期：平台运维跨租户只读，目标租户内文档全量可见（仍受 RLS 与 tenant_id 约束）。
     */
    @Select("""
            SELECT d.id AS "docId", d.title AS "title", d.doc_type AS "docType",
                   d.content_format AS "contentFormat", d.owner_id AS "ownerId",
                   d.current_version AS "currentVersion", d.secret_level AS "secretLevel",
                   d.share_scope AS "shareScope", d.status AS "status", CAST(d.folder_id AS varchar) AS "folderId",
                   (EXTRACT(EPOCH FROM d.updated_at) * 1000)::bigint AS "updatedAt"
            FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.deleted = 0
            """ + SEARCH_FILTER + """
            ORDER BY d.updated_at DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<Map<String, Object>> listDocumentsForOps(@Param("tenantId") long tenantId,
                                                  @Param("keyword") String keyword,
                                                  @Param("offset") int offset, @Param("size") int size);

    @Select("""
            SELECT count(1)
            FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.deleted = 0
            """ + SEARCH_FILTER + """
            """)
    long countDocumentsForOps(@Param("tenantId") long tenantId, @Param("keyword") String keyword);

    /**
     * 员工自助：只返回 owner_id 等于当前登录用户的文档。
     */
    @Select("""
            SELECT d.id AS "docId", d.title AS "title", d.doc_type AS "docType",
                   d.content_format AS "contentFormat", d.owner_id AS "ownerId",
                   d.current_version AS "currentVersion", d.secret_level AS "secretLevel",
                   d.share_scope AS "shareScope", d.status AS "status", CAST(d.folder_id AS varchar) AS "folderId",
                   (EXTRACT(EPOCH FROM d.updated_at) * 1000)::bigint AS "updatedAt"
            FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.owner_id = #{userId} AND d.deleted = 0
            """ + SEARCH_FILTER + """
            ORDER BY d.updated_at DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<Map<String, Object>> listDocumentsByOwner(@Param("tenantId") long tenantId, @Param("userId") long userId,
                                                   @Param("keyword") String keyword, @Param("offset") int offset,
                                                   @Param("size") int size);

    @Select("""
            SELECT count(1)
            FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.owner_id = #{userId} AND d.deleted = 0
            """ + SEARCH_FILTER + """
            """)
    long countDocumentsByOwner(@Param("tenantId") long tenantId, @Param("userId") long userId,
                               @Param("keyword") String keyword);

    /**
     * 员工自助：共享给我的文档（本人为 USER 协作者，排除本人创建）。
     */
    @Select("""
            SELECT d.id AS "docId", d.title AS "title", d.doc_type AS "docType",
                   d.content_format AS "contentFormat", d.owner_id AS "ownerId",
                   d.current_version AS "currentVersion", d.secret_level AS "secretLevel",
                   d.share_scope AS "shareScope", d.status AS "status", CAST(d.folder_id AS varchar) AS "folderId",
                   (EXTRACT(EPOCH FROM d.updated_at) * 1000)::bigint AS "updatedAt"
            FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.owner_id <> #{userId} AND d.deleted = 0
            """ + SEARCH_FILTER + """
              AND EXISTS (SELECT 1 FROM collab_document_collaborator c
                          WHERE c.tenant_id = d.tenant_id AND c.document_id = d.id
                            AND c.subject_type = 'USER' AND c.subject_id = #{userId} AND c.deleted = 0)
            ORDER BY d.updated_at DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<Map<String, Object>> listSharedDocuments(@Param("tenantId") long tenantId,
                                                  @Param("userId") long userId,
                                                  @Param("keyword") String keyword,
                                                  @Param("offset") int offset, @Param("size") int size);

    @Select("""
            SELECT count(1)
            FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.owner_id <> #{userId} AND d.deleted = 0
            """ + SEARCH_FILTER + """
              AND EXISTS (SELECT 1 FROM collab_document_collaborator c
                          WHERE c.tenant_id = d.tenant_id AND c.document_id = d.id
                            AND c.subject_type = 'USER' AND c.subject_id = #{userId} AND c.deleted = 0)
            """)
    long countSharedDocuments(@Param("tenantId") long tenantId, @Param("userId") long userId,
                              @Param("keyword") String keyword);

    // ---------- B21 回收站 ----------

    @Select("""
            SELECT id AS "docId", owner_id AS "ownerId", secret_level AS "secretLevel", deleted AS "deleted"
            FROM collab_document
            WHERE tenant_id = #{tenantId} AND id = CAST(#{docId} AS uuid) AND deleted = 1
            """)
    Map<String, Object> findDeletedDocument(@Param("tenantId") long tenantId, @Param("docId") String docId);

    @Update("""
            UPDATE collab_document SET deleted = 1, updated_by = #{userId}, updated_at = now(),
                   version = version + 1
            WHERE tenant_id = #{tenantId} AND id = CAST(#{docId} AS uuid) AND deleted = 0
            """)
    int softDeleteDocument(@Param("tenantId") long tenantId, @Param("docId") String docId,
                           @Param("userId") long userId);

    @Update("""
            UPDATE collab_document SET deleted = 0, updated_by = #{userId}, updated_at = now(),
                   version = version + 1
            WHERE tenant_id = #{tenantId} AND id = CAST(#{docId} AS uuid) AND deleted = 1
            """)
    int restoreDocument(@Param("tenantId") long tenantId, @Param("docId") String docId,
                        @Param("userId") long userId);

    @Select("""
            SELECT d.id AS "docId", d.title AS "title", d.doc_type AS "docType",
                   d.content_format AS "contentFormat", d.owner_id AS "ownerId",
                   d.current_version AS "currentVersion", d.secret_level AS "secretLevel",
                   d.share_scope AS "shareScope", d.status AS "status", CAST(d.folder_id AS varchar) AS "folderId",
                   (EXTRACT(EPOCH FROM d.updated_at) * 1000)::bigint AS "updatedAt"
            FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.owner_id = #{userId} AND d.deleted = 1
            """ + SEARCH_FILTER + """
            ORDER BY d.updated_at DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<Map<String, Object>> listDeletedDocuments(@Param("tenantId") long tenantId, @Param("userId") long userId,
                                                   @Param("keyword") String keyword, @Param("offset") int offset,
                                                   @Param("size") int size);

    @Select("""
            SELECT count(1) FROM collab_document d
            WHERE d.tenant_id = #{tenantId} AND d.owner_id = #{userId} AND d.deleted = 1
            """ + SEARCH_FILTER)
    long countDeletedDocuments(@Param("tenantId") long tenantId, @Param("userId") long userId,
                               @Param("keyword") String keyword);

    @Update("""
            UPDATE collab_document
            SET title = COALESCE(#{title,jdbcType=VARCHAR}, title),
                content_cipher = COALESCE(#{contentCipher,jdbcType=VARCHAR}, content_cipher),
                content_hash = COALESCE(#{contentHash,jdbcType=VARCHAR}, content_hash),
                content_format = COALESCE(#{contentFormat,jdbcType=VARCHAR}, content_format),
                current_version = #{newVersion}, status = 'DRAFT', updated_by = #{userId}
            WHERE tenant_id = #{tenantId} AND id = CAST(#{docId} AS uuid) AND deleted = 0
              AND current_version = #{expectedVersion}
            """)
    int updateContent(@Param("tenantId") long tenantId, @Param("docId") String docId,
                      @Param("title") String title, @Param("contentCipher") String contentCipher,
                      @Param("contentHash") String contentHash, @Param("contentFormat") String contentFormat,
                      @Param("newVersion") int newVersion,
                      @Param("expectedVersion") int expectedVersion, @Param("userId") long userId);

    /**
     * COL-07 二期实时协同写回：正文整体覆盖（允许清空），不做 COALESCE，否则空正文会把上一次的内容保留下来；
     * 标题可选，传空时保持原值。仍以 current_version 做乐观校验。
     */
    @Update("""
            UPDATE collab_document
            SET title = COALESCE(#{title,jdbcType=VARCHAR}, title),
                content_cipher = #{contentCipher,jdbcType=VARCHAR},
                content_hash = #{contentHash,jdbcType=VARCHAR},
                content_format = #{contentFormat},
                current_version = #{newVersion}, status = 'DRAFT', updated_by = #{userId}
            WHERE tenant_id = #{tenantId} AND id = CAST(#{docId} AS uuid) AND deleted = 0
              AND current_version = #{expectedVersion}
            """)
    int overwriteContent(@Param("tenantId") long tenantId, @Param("docId") String docId,
                         @Param("title") String title,
                         @Param("contentCipher") String contentCipher, @Param("contentHash") String contentHash,
                         @Param("contentFormat") String contentFormat,
                         @Param("newVersion") int newVersion,
                         @Param("expectedVersion") int expectedVersion, @Param("userId") long userId);

    @Insert("""
            INSERT INTO collab_document_version
                (id, tenant_id, document_id, version_no, content_cipher, content_format, editor_id, version_type,
                 created_by)
            VALUES (#{id}, #{tenantId}, CAST(#{docId} AS uuid), #{versionNo}, #{contentCipher,jdbcType=VARCHAR},
                    #{contentFormat,jdbcType=VARCHAR}, #{editorId}, #{versionType}, #{editorId})
            ON CONFLICT (tenant_id, document_id, version_no) DO NOTHING
            """)
    void insertVersion(@Param("id") long id, @Param("tenantId") long tenantId, @Param("docId") String docId,
                       @Param("versionNo") int versionNo, @Param("contentCipher") String contentCipher,
                       @Param("contentFormat") String contentFormat,
                       @Param("editorId") Long editorId, @Param("versionType") String versionType);

    @Select("""
            SELECT version_no AS "versionNo", content_cipher AS "contentCipher",
                   content_format AS "contentFormat", editor_id AS "editorId",
                   version_type AS "versionType", (EXTRACT(EPOCH FROM created_at) * 1000)::bigint AS "createdAt"
            FROM collab_document_version
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid)
              AND version_no = #{versionNo} AND deleted = 0
            """)
    Map<String, Object> findVersion(@Param("tenantId") long tenantId, @Param("docId") String docId,
                                    @Param("versionNo") int versionNo);

    /** 最近一条快照版本的创建时间（毫秒），用于按时间 checkpoint 控制版本密度。 */
    @Select("""
            SELECT (EXTRACT(EPOCH FROM created_at) * 1000)::bigint
            FROM collab_document_version
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid) AND deleted = 0
            ORDER BY version_no DESC
            LIMIT 1
            """)
    Long latestVersionCreatedAt(@Param("tenantId") long tenantId, @Param("docId") String docId);

    // ---------- COL-07 二期批次 3：Yjs 状态持久化 ----------

    @Select("""
            SELECT state_cipher AS "stateCipher", state_bytes AS "stateBytes", last_seq AS "lastSeq"
            FROM collab_doc_state
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid) AND deleted = 0
            """)
    Map<String, Object> findDocState(@Param("tenantId") long tenantId, @Param("docId") String docId);

    @Insert("""
            INSERT INTO collab_doc_state
                (id, tenant_id, document_id, state_cipher, state_hash, state_bytes, last_seq, created_by, updated_by)
            VALUES (#{id}, #{tenantId}, CAST(#{docId} AS uuid), #{stateCipher}, #{stateHash}, #{stateBytes},
                    #{lastSeq}, #{userId}, #{userId})
            ON CONFLICT (tenant_id, document_id) DO UPDATE
            SET state_cipher = EXCLUDED.state_cipher,
                state_hash = EXCLUDED.state_hash,
                state_bytes = EXCLUDED.state_bytes,
                last_seq = GREATEST(collab_doc_state.last_seq, EXCLUDED.last_seq),
                updated_by = EXCLUDED.updated_by,
                updated_at = now(),
                deleted = 0,
                version = collab_doc_state.version + 1
            """)
    void upsertDocState(@Param("id") long id, @Param("tenantId") long tenantId,
                        @Param("docId") String docId, @Param("stateCipher") String stateCipher,
                        @Param("stateHash") String stateHash, @Param("stateBytes") long stateBytes,
                        @Param("lastSeq") long lastSeq, @Param("userId") long userId);

    @Select("""
            SELECT COALESCE(MAX(seq), 0) FROM collab_doc_update
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid) AND deleted = 0
            """)
    long maxDocUpdateSeq(@Param("tenantId") long tenantId, @Param("docId") String docId);

    @Insert("""
            INSERT INTO collab_doc_update
                (id, tenant_id, document_id, seq, update_cipher, update_bytes, author_id)
            VALUES (#{id}, #{tenantId}, CAST(#{docId} AS uuid), #{seq}, #{updateCipher}, #{updateBytes}, #{userId})
            ON CONFLICT (tenant_id, document_id, seq) DO NOTHING
            """)
    void insertDocUpdate(@Param("id") long id, @Param("tenantId") long tenantId,
                         @Param("docId") String docId, @Param("seq") long seq,
                         @Param("updateCipher") String updateCipher, @Param("updateBytes") int updateBytes,
                         @Param("userId") long userId);

    @Select("""
            SELECT seq, update_cipher AS "updateCipher"
            FROM collab_doc_update
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid)
              AND deleted = 0 AND seq > #{afterSeq}
            ORDER BY seq
            LIMIT #{limit}
            """)
    List<Map<String, Object>> listDocUpdatesAfter(@Param("tenantId") long tenantId,
                                                  @Param("docId") String docId,
                                                  @Param("afterSeq") long afterSeq,
                                                  @Param("limit") int limit);

    @Delete("""
            DELETE FROM collab_doc_update
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid) AND seq <= #{seq}
            """)
    int deleteDocUpdatesUpTo(@Param("tenantId") long tenantId, @Param("docId") String docId,
                             @Param("seq") long seq);

    @Select("""
            SELECT version_no AS "versionNo", editor_id AS "editorId", version_type AS "versionType",
                   (EXTRACT(EPOCH FROM created_at) * 1000)::bigint AS "createdAt"
            FROM collab_document_version
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid) AND deleted = 0
            ORDER BY version_no DESC
            LIMIT #{size} OFFSET #{offset}
            """)
    List<Map<String, Object>> listVersions(@Param("tenantId") long tenantId, @Param("docId") String docId,
                                           @Param("offset") int offset, @Param("size") int size);

    @Select("""
            SELECT count(1) FROM collab_document_version
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid) AND deleted = 0
            """)
    long countVersions(@Param("tenantId") long tenantId, @Param("docId") String docId);

    /** COL-19：判定孤儿图片时，需把当前正文与全部历史版本并集视为"存活引用"。 */
    @Select("""
            SELECT version_no AS "versionNo", content_cipher AS "contentCipher",
                   content_format AS "contentFormat"
            FROM collab_document_version
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid) AND deleted = 0
            """)
    List<Map<String, Object>> listVersionContents(@Param("tenantId") long tenantId,
                                                  @Param("docId") String docId);

    @Insert("""
            INSERT INTO collab_document_collaborator
                (id, tenant_id, document_id, subject_type, subject_id, permission, granted_by, created_by)
            VALUES (#{id}, #{tenantId}, CAST(#{docId} AS uuid), #{subjectType}, #{subjectId}, #{permission},
                    #{userId}, #{userId})
            """)
    void insertCollaborator(@Param("id") long id, @Param("tenantId") long tenantId, @Param("docId") String docId,
                            @Param("subjectType") String subjectType, @Param("subjectId") long subjectId,
                            @Param("permission") String permission, @Param("userId") long userId);

    @Select("""
            SELECT id AS "collaboratorId", subject_type AS "subjectType", subject_id AS "subjectId",
                   permission AS "permission", granted_by AS "grantedBy"
            FROM collab_document_collaborator
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid) AND deleted = 0
            ORDER BY created_at
            """)
    List<Map<String, Object>> listCollaborators(@Param("tenantId") long tenantId, @Param("docId") String docId);

    @Select("""
            SELECT permission AS permission FROM collab_document_collaborator
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid)
              AND subject_type = 'USER' AND subject_id = #{userId} AND deleted = 0
            """)
    String findCollaboratorPermission(@Param("tenantId") long tenantId, @Param("docId") String docId,
                                      @Param("userId") long userId);

    @Update("""
            UPDATE collab_document SET link_token = #{linkToken}, link_expire_at = #{expireAt},
                   share_scope = 'LINK', updated_by = #{userId}
            WHERE tenant_id = #{tenantId} AND id = CAST(#{docId} AS uuid) AND deleted = 0
            """)
    void setShareLink(@Param("tenantId") long tenantId, @Param("docId") String docId,
                      @Param("linkToken") String linkToken,
                      @Param("expireAt") java.time.OffsetDateTime expireAt, @Param("userId") long userId);

    @Select("""
            SELECT id AS "docId", title AS "title", owner_id AS "ownerId", secret_level AS "secretLevel",
                   current_version AS "currentVersion", content_cipher AS "contentCipher",
                   content_format AS "contentFormat",
                   (EXTRACT(EPOCH FROM link_expire_at) * 1000)::bigint AS "linkExpireAt"
            FROM collab_document
            WHERE tenant_id = #{tenantId} AND link_token = #{linkToken} AND deleted = 0 AND share_scope = 'LINK'
            """)
    Map<String, Object> findByLinkToken(@Param("tenantId") long tenantId, @Param("linkToken") String linkToken);

    @Insert("""
            INSERT INTO collab_document_comment
                (id, tenant_id, document_id, parent_id, author_id, content_cipher, anchor, mention_ids, created_by)
            VALUES (#{id}, #{tenantId}, CAST(#{docId} AS uuid), #{parentId,jdbcType=BIGINT}, #{authorId},
                    #{contentCipher}, CAST(#{anchor,jdbcType=VARCHAR} AS jsonb),
                    CAST(#{mentionIds,jdbcType=VARCHAR} AS bigint[]), #{authorId})
            """)
    void insertComment(@Param("id") long id, @Param("tenantId") long tenantId, @Param("docId") String docId,
                       @Param("parentId") Long parentId, @Param("authorId") long authorId,
                       @Param("contentCipher") String contentCipher, @Param("anchor") String anchor,
                       @Param("mentionIds") String mentionIds);

    @Select("""
            SELECT id AS "commentId", parent_id AS "parentId", author_id AS "authorId",
                   content_cipher AS "contentCipher", resolved AS "resolved",
                   (EXTRACT(EPOCH FROM created_at) * 1000)::bigint AS "createdAt"
            FROM collab_document_comment
            WHERE tenant_id = #{tenantId} AND document_id = CAST(#{docId} AS uuid) AND deleted = 0
            ORDER BY created_at
            """)
    List<Map<String, Object>> listComments(@Param("tenantId") long tenantId, @Param("docId") String docId);
}
