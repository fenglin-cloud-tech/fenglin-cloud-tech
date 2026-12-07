package com.fenglin.file.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface FileMapper {

    String LIST_FILTERS = """
               AND (CAST(#{keyword,jdbcType=VARCHAR} AS varchar) IS NULL
                    OR f.name ILIKE '%' || #{keyword} || '%'
                    OR f.file_no ILIKE '%' || #{keyword} || '%')
               AND (CAST(#{ext,jdbcType=VARCHAR} AS varchar) IS NULL OR f.ext = #{ext})
               AND (CAST(#{bizType,jdbcType=VARCHAR} AS varchar) IS NULL OR f.biz_type = #{bizType})
               AND (CAST(#{status,jdbcType=VARCHAR} AS varchar) IS NULL OR f.status = #{status})
               AND (CAST(#{scanStatus,jdbcType=VARCHAR} AS varchar) IS NULL
                    OR f.virus_scan_status = #{scanStatus})
               AND (CAST(#{uploaderId,jdbcType=BIGINT} AS bigint) IS NULL OR f.created_by = #{uploaderId})
               AND (CAST(#{createdFrom,jdbcType=TIMESTAMP_WITH_TIMEZONE} AS timestamptz) IS NULL
                    OR f.created_at >= #{createdFrom})
               AND (CAST(#{createdTo,jdbcType=TIMESTAMP_WITH_TIMEZONE} AS timestamptz) IS NULL
                    OR f.created_at <= #{createdTo})
            """;

    @Insert("""
            INSERT INTO hub_file (id, tenant_id, file_no, name, ext, size, md5, storage_type, bucket, object_key,
                                  biz_type, biz_id, sec_level, status, virus_scanned,
                                  created_by, created_at, updated_by, updated_at, deleted, version)
            VALUES (#{id}, #{tenantId}, #{fileNo}, #{name}, #{ext,jdbcType=VARCHAR}, #{size}, #{md5}, 'MINIO',
                    #{bucket}, #{objectKey}, #{bizType,jdbcType=VARCHAR}, #{bizId,jdbcType=VARCHAR},
                    #{secLevel}, #{status}, #{virusScanned},
                    #{operatorId,jdbcType=BIGINT}, now(), #{operatorId,jdbcType=BIGINT}, now(), 0, 0)
            """)
    int insert(@Param("id") long id,
               @Param("tenantId") long tenantId,
               @Param("fileNo") String fileNo,
               @Param("name") String name,
               @Param("ext") String ext,
               @Param("size") long size,
               @Param("md5") String md5,
               @Param("bucket") String bucket,
               @Param("objectKey") String objectKey,
               @Param("bizType") String bizType,
               @Param("bizId") String bizId,
               @Param("secLevel") int secLevel,
               @Param("status") String status,
               @Param("virusScanned") int virusScanned,
               @Param("operatorId") Long operatorId);

    @Select("""
            SELECT id, file_no, name, ext, size, md5, storage_type, bucket, object_key, biz_type, biz_id,
                   sec_level, status, virus_scanned, virus_scan_status, virus_scanned_at,
                   created_by, created_at
              FROM hub_file
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    Map<String, Object> findById(@Param("tenantId") long tenantId, @Param("id") long id);

    @Select("""
            SELECT id, file_no, name, ext, size, md5, bucket, object_key, status
              FROM hub_file
             WHERE tenant_id = #{tenantId} AND md5 = #{md5} AND size = #{size}
               AND status = 'AVAILABLE' AND deleted = 0
             ORDER BY created_at ASC
             LIMIT 1
            """)
    Map<String, Object> findReusable(@Param("tenantId") long tenantId,
                                     @Param("md5") String md5,
                                     @Param("size") long size);

    @Select("""
            SELECT COALESCE(sum(size), 0) FROM hub_file
             WHERE tenant_id = #{tenantId} AND deleted = 0
            """)
    long sumSize(@Param("tenantId") long tenantId);

    @Select("""
            SELECT f.id, f.file_no, f.name, f.ext, f.size, f.md5, f.biz_type, f.biz_id, f.sec_level,
                   f.status, f.virus_scanned, f.virus_scan_status, f.virus_scanned_at, f.created_by,
                   COALESCE(u.real_name, u.nickname, u.username, '用户' || f.created_by) AS uploader_name,
                   f.created_at
              FROM hub_file f
              LEFT JOIN hub_user u ON u.tenant_id = f.tenant_id AND u.id = f.created_by AND u.deleted = 0
             WHERE f.tenant_id = #{tenantId} AND f.deleted = 0
            """ + LIST_FILTERS + """
             ORDER BY f.created_at DESC, f.id DESC
             LIMIT #{limit} OFFSET #{offset}
            """)
    List<Map<String, Object>> listRecords(@Param("tenantId") long tenantId,
                                          @Param("keyword") String keyword,
                                          @Param("ext") String ext,
                                          @Param("bizType") String bizType,
                                          @Param("status") String status,
                                          @Param("scanStatus") String scanStatus,
                                          @Param("uploaderId") Long uploaderId,
                                          @Param("createdFrom") OffsetDateTime createdFrom,
                                          @Param("createdTo") OffsetDateTime createdTo,
                                          @Param("limit") int limit,
                                          @Param("offset") int offset);

    @Select("""
            SELECT count(1) FROM hub_file f
             WHERE f.tenant_id = #{tenantId} AND f.deleted = 0
            """ + LIST_FILTERS)
    long countRecords(@Param("tenantId") long tenantId,
                      @Param("keyword") String keyword,
                      @Param("ext") String ext,
                      @Param("bizType") String bizType,
                      @Param("status") String status,
                      @Param("scanStatus") String scanStatus,
                      @Param("uploaderId") Long uploaderId,
                      @Param("createdFrom") OffsetDateTime createdFrom,
                      @Param("createdTo") OffsetDateTime createdTo);

    @Update("""
            UPDATE hub_file
               SET virus_scan_status = #{scanStatus},
                   virus_scanned = CASE WHEN #{scanStatus} = 'CLEAN' THEN 1 ELSE 0 END,
                   virus_scanned_at = CASE WHEN #{scanStatus} = 'UNSCANNED' THEN NULL ELSE now() END,
                   updated_by = #{operatorId,jdbcType=BIGINT},
                   updated_at = now()
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int updateScanStatus(@Param("tenantId") long tenantId, @Param("id") long id,
                         @Param("scanStatus") String scanStatus, @Param("operatorId") Long operatorId);
}
