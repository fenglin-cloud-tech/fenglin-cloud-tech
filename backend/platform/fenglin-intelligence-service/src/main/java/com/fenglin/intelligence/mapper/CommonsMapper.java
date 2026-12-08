package com.fenglin.intelligence.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Map;

/**
 * 云智公共表访问：租户密钥、幂等记录。
 */
@Mapper
public interface CommonsMapper {

    @Select("""
            SELECT id AS "id", salt AS "tenantSalt", key_version AS "keyVersion",
                   dek_cipher AS "dekCipher", key_id AS "keyId", wrapped_by AS "wrappedBy"
            FROM ai_tenant_key
            WHERE tenant_id = #{tenantId} AND key_status = 'ACTIVE' AND deleted = 0
            ORDER BY key_version DESC
            LIMIT 1
            """)
    Map<String, Object> findActiveTenantKey(@Param("tenantId") long tenantId);

    @Insert("""
            INSERT INTO ai_tenant_key
                (id, tenant_id, key_version, dek_cipher, salt, key_status, key_id, wrapped_by, created_by)
            VALUES (#{id}, #{tenantId}, #{keyVersion}, #{dekCipher}, #{tenantSalt}, 'ACTIVE',
                    #{keyId}, #{wrappedBy}, #{userId})
            """)
    void insertTenantKey(@Param("id") long id, @Param("tenantId") long tenantId,
                         @Param("keyVersion") int keyVersion, @Param("dekCipher") String dekCipher,
                         @Param("tenantSalt") String tenantSalt, @Param("keyId") String keyId,
                         @Param("wrappedBy") String wrappedBy, @Param("userId") long userId);

    @Update("""
            UPDATE ai_tenant_key
               SET dek_cipher = #{dekCipher}, key_version = #{keyVersion}, key_status = 'ACTIVE',
                   key_id = #{keyId}, wrapped_by = #{wrappedBy}, updated_by = #{userId}
             WHERE id = #{id}
            """)
    int updateTenantDek(@Param("id") long id, @Param("keyVersion") int keyVersion,
                        @Param("dekCipher") String dekCipher, @Param("keyId") String keyId,
                        @Param("wrappedBy") String wrappedBy, @Param("userId") long userId);

    @Select("SELECT biz_id FROM ai_idempotency_record "
            + "WHERE tenant_id = #{tenantId} AND api_path = #{apiPath} AND idem_key = #{idemKey} AND deleted = 0 "
            + "ORDER BY id DESC LIMIT 1")
    Long findIdempotentBizId(@Param("tenantId") long tenantId, @Param("apiPath") String apiPath,
                             @Param("idemKey") String idemKey);

    @Insert("INSERT INTO ai_idempotency_record (id, tenant_id, idem_key, api_path, biz_id, created_by) "
            + "VALUES (#{id}, #{tenantId}, #{idemKey}, #{apiPath}, #{bizId}, #{userId})")
    void insertIdempotencyRecord(@Param("id") long id, @Param("tenantId") long tenantId,
                                 @Param("apiPath") String apiPath, @Param("idemKey") String idemKey,
                                 @Param("bizId") long bizId, @Param("userId") long userId);
}
