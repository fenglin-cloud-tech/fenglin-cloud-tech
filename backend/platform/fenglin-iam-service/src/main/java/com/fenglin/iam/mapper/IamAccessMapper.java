package com.fenglin.iam.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

/**
 * B3 IAM 岗位、数据权限、字段权限与组织成员列表。
 * 表结构沿用 V1_0_27（hub_position / hub_data_scope / hub_field_permission / hub_user_org），本次不新增 DDL。
 */
@Mapper
public interface IamAccessMapper {

    // ---------------------------------------------------------------- 岗位

    @Select("""
            <script>
            SELECT p.id, p.code, p.name, p.rank, p.org_id, p.status,
                   (SELECT count(*) FROM hub_user_position up
                     WHERE up.tenant_id = p.tenant_id AND up.position_id = p.id AND up.deleted = 0)
                     AS member_count
              FROM hub_position p
             WHERE p.tenant_id = #{tenantId} AND p.deleted = 0
             <if test="keyword != null and keyword != ''">
               AND (p.code LIKE '%' || #{keyword} || '%' OR p.name LIKE '%' || #{keyword} || '%')
             </if>
             <if test="status != null and status != ''">AND p.status = #{status}</if>
             ORDER BY p.id DESC
             LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Map<String, Object>> listPositions(@Param("tenantId") long tenantId,
                                            @Param("keyword") String keyword,
                                            @Param("status") String status,
                                            @Param("limit") int limit,
                                            @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(*) FROM hub_position p
             WHERE p.tenant_id = #{tenantId} AND p.deleted = 0
             <if test="keyword != null and keyword != ''">
               AND (p.code LIKE '%' || #{keyword} || '%' OR p.name LIKE '%' || #{keyword} || '%')
             </if>
             <if test="status != null and status != ''">AND p.status = #{status}</if>
            </script>
            """)
    long countPositions(@Param("tenantId") long tenantId,
                        @Param("keyword") String keyword,
                        @Param("status") String status);

    @Select("""
            SELECT p.id, p.code, p.name, p.rank, p.org_id, p.status,
                   (SELECT count(*) FROM hub_user_position up
                     WHERE up.tenant_id = p.tenant_id AND up.position_id = p.id AND up.deleted = 0)
                     AS member_count
              FROM hub_position p
             WHERE p.tenant_id = #{tenantId} AND p.id = #{id} AND p.deleted = 0
            """)
    Map<String, Object> findPosition(@Param("tenantId") long tenantId, @Param("id") long id);

    @Select("""
            SELECT count(*) FROM hub_position
             WHERE tenant_id = #{tenantId} AND code = #{code}
            """)
    long countPositionCode(@Param("tenantId") long tenantId, @Param("code") String code);

    @Select("""
            SELECT count(*) FROM hub_user_position
             WHERE tenant_id = #{tenantId} AND position_id = #{positionId} AND deleted = 0
            """)
    long countPositionMembers(@Param("tenantId") long tenantId, @Param("positionId") long positionId);

    @Insert("""
            INSERT INTO hub_position (id, tenant_id, code, name, rank, org_id, status,
                                      created_by, created_at, updated_by, updated_at, deleted, version)
            VALUES (#{id}, #{tenantId}, #{code}, #{name}, #{rank,jdbcType=VARCHAR}, #{orgId,jdbcType=BIGINT},
                    'ACTIVE', #{operatorId,jdbcType=BIGINT}, now(), #{operatorId,jdbcType=BIGINT}, now(), 0, 0)
            """)
    int insertPosition(@Param("id") long id,
                       @Param("tenantId") long tenantId,
                       @Param("code") String code,
                       @Param("name") String name,
                       @Param("rank") String rank,
                       @Param("orgId") Long orgId,
                       @Param("operatorId") Long operatorId);

    @Update("""
            <script>
            UPDATE hub_position
            <set>
              <if test="name != null">name = #{name},</if>
              <if test="rank != null">rank = #{rank},</if>
              <if test="orgIdSet">org_id = #{orgId,jdbcType=BIGINT},</if>
              <if test="status != null">status = #{status},</if>
              updated_by = #{operatorId,jdbcType=BIGINT},
              updated_at = now(),
              version = version + 1
            </set>
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            </script>
            """)
    int updatePosition(@Param("tenantId") long tenantId,
                       @Param("id") long id,
                       @Param("name") String name,
                       @Param("rank") String rank,
                       @Param("orgIdSet") boolean orgIdSet,
                       @Param("orgId") Long orgId,
                       @Param("status") String status,
                       @Param("operatorId") Long operatorId);

    @Update("""
            UPDATE hub_position
               SET deleted = 1, updated_by = #{operatorId,jdbcType=BIGINT},
                   updated_at = now(), version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int softDeletePosition(@Param("tenantId") long tenantId,
                           @Param("id") long id,
                           @Param("operatorId") Long operatorId);

    // ---------------------------------------------------------------- 数据权限

    @Select("""
            <script>
            SELECT id, subject_type, subject_id, resource_type, scope_type, custom_dept_ids, rule_expr
              FROM hub_data_scope
             WHERE tenant_id = #{tenantId} AND deleted = 0
             <if test="subjectType != null and subjectType != ''">AND subject_type = #{subjectType}</if>
             <if test="subjectId != null">AND subject_id = #{subjectId}</if>
             <if test="resourceType != null and resourceType != ''">AND resource_type = #{resourceType}</if>
             ORDER BY id DESC
             LIMIT #{limit}
            </script>
            """)
    List<Map<String, Object>> listDataScopes(@Param("tenantId") long tenantId,
                                             @Param("subjectType") String subjectType,
                                             @Param("subjectId") Long subjectId,
                                             @Param("resourceType") String resourceType,
                                             @Param("limit") int limit);

    @Select("""
            SELECT id, subject_type, subject_id, resource_type, scope_type, custom_dept_ids, rule_expr
              FROM hub_data_scope
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    Map<String, Object> findDataScope(@Param("tenantId") long tenantId, @Param("id") long id);

    @Insert("""
            INSERT INTO hub_data_scope (id, tenant_id, subject_type, subject_id, resource_type, scope_type,
                                        custom_dept_ids, rule_expr, created_by, created_at, updated_by,
                                        updated_at, deleted, version)
            VALUES (#{id}, #{tenantId}, #{subjectType}, #{subjectId}, #{resourceType}, #{scopeType},
                    #{customDeptIds,jdbcType=VARCHAR}, #{ruleExpr,jdbcType=VARCHAR},
                    #{operatorId,jdbcType=BIGINT}, now(), #{operatorId,jdbcType=BIGINT}, now(), 0, 0)
            ON CONFLICT (tenant_id, subject_type, subject_id, resource_type)
            DO UPDATE SET scope_type = EXCLUDED.scope_type,
                          custom_dept_ids = EXCLUDED.custom_dept_ids,
                          rule_expr = EXCLUDED.rule_expr,
                          deleted = 0,
                          updated_by = EXCLUDED.updated_by,
                          updated_at = now(),
                          version = hub_data_scope.version + 1
            """)
    int upsertDataScope(@Param("id") long id,
                        @Param("tenantId") long tenantId,
                        @Param("subjectType") String subjectType,
                        @Param("subjectId") long subjectId,
                        @Param("resourceType") String resourceType,
                        @Param("scopeType") String scopeType,
                        @Param("customDeptIds") String customDeptIds,
                        @Param("ruleExpr") String ruleExpr,
                        @Param("operatorId") Long operatorId);

    @Update("""
            UPDATE hub_data_scope
               SET deleted = 1, updated_by = #{operatorId,jdbcType=BIGINT},
                   updated_at = now(), version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int softDeleteDataScope(@Param("tenantId") long tenantId,
                            @Param("id") long id,
                            @Param("operatorId") Long operatorId);

    // ---------------------------------------------------------------- 字段权限

    @Select("""
            <script>
            SELECT id, subject_type, subject_id, resource_type, field_name, access
              FROM hub_field_permission
             WHERE tenant_id = #{tenantId} AND deleted = 0
             <if test="subjectType != null and subjectType != ''">AND subject_type = #{subjectType}</if>
             <if test="subjectId != null">AND subject_id = #{subjectId}</if>
             <if test="resourceType != null and resourceType != ''">AND resource_type = #{resourceType}</if>
             ORDER BY resource_type, field_name
             LIMIT #{limit}
            </script>
            """)
    List<Map<String, Object>> listFieldPermissions(@Param("tenantId") long tenantId,
                                                   @Param("subjectType") String subjectType,
                                                   @Param("subjectId") Long subjectId,
                                                   @Param("resourceType") String resourceType,
                                                   @Param("limit") int limit);

    @Select("""
            SELECT id, subject_type, subject_id, resource_type, field_name, access
              FROM hub_field_permission
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    Map<String, Object> findFieldPermission(@Param("tenantId") long tenantId, @Param("id") long id);

    @Update("""
            UPDATE hub_field_permission
               SET deleted = 1, updated_by = #{operatorId,jdbcType=BIGINT},
                   updated_at = now(), version = version + 1
             WHERE tenant_id = #{tenantId} AND subject_type = #{subjectType} AND subject_id = #{subjectId}
               AND resource_type = #{resourceType} AND deleted = 0
            """)
    int clearFieldPermissions(@Param("tenantId") long tenantId,
                              @Param("subjectType") String subjectType,
                              @Param("subjectId") long subjectId,
                              @Param("resourceType") String resourceType,
                              @Param("operatorId") Long operatorId);

    @Insert("""
            INSERT INTO hub_field_permission (id, tenant_id, subject_type, subject_id, resource_type,
                                              field_name, access, created_by, created_at, updated_by,
                                              updated_at, deleted, version)
            VALUES (#{id}, #{tenantId}, #{subjectType}, #{subjectId}, #{resourceType}, #{fieldName}, #{access},
                    #{operatorId,jdbcType=BIGINT}, now(), #{operatorId,jdbcType=BIGINT}, now(), 0, 0)
            ON CONFLICT (tenant_id, subject_type, subject_id, resource_type, field_name)
            DO UPDATE SET access = EXCLUDED.access,
                          deleted = 0,
                          updated_by = EXCLUDED.updated_by,
                          updated_at = now(),
                          version = hub_field_permission.version + 1
            """)
    int upsertFieldPermission(@Param("id") long id,
                              @Param("tenantId") long tenantId,
                              @Param("subjectType") String subjectType,
                              @Param("subjectId") long subjectId,
                              @Param("resourceType") String resourceType,
                              @Param("fieldName") String fieldName,
                              @Param("access") String access,
                              @Param("operatorId") Long operatorId);

    @Update("""
            UPDATE hub_field_permission
               SET deleted = 1, updated_by = #{operatorId,jdbcType=BIGINT},
                   updated_at = now(), version = version + 1
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int softDeleteFieldPermission(@Param("tenantId") long tenantId,
                                  @Param("id") long id,
                                  @Param("operatorId") Long operatorId);

    // ---------------------------------------------------------------- 组织成员

    @Select("""
            <script>
            SELECT u.id, u.username, u.employee_no, u.real_name, u.status, uo.is_primary
              FROM hub_user_org uo
              JOIN hub_user u ON u.id = uo.user_id AND u.tenant_id = uo.tenant_id AND u.deleted = 0
             WHERE uo.tenant_id = #{tenantId} AND uo.org_id = #{orgId} AND uo.deleted = 0
             <if test="keyword != null and keyword != ''">
               AND (u.username LIKE '%' || #{keyword} || '%'
                    OR u.real_name LIKE '%' || #{keyword} || '%'
                    OR u.employee_no LIKE '%' || #{keyword} || '%')
             </if>
             ORDER BY uo.is_primary DESC, u.id
             LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<Map<String, Object>> listOrgMembers(@Param("tenantId") long tenantId,
                                             @Param("orgId") long orgId,
                                             @Param("keyword") String keyword,
                                             @Param("limit") int limit,
                                             @Param("offset") int offset);

    @Select("""
            <script>
            SELECT count(*)
              FROM hub_user_org uo
              JOIN hub_user u ON u.id = uo.user_id AND u.tenant_id = uo.tenant_id AND u.deleted = 0
             WHERE uo.tenant_id = #{tenantId} AND uo.org_id = #{orgId} AND uo.deleted = 0
             <if test="keyword != null and keyword != ''">
               AND (u.username LIKE '%' || #{keyword} || '%'
                    OR u.real_name LIKE '%' || #{keyword} || '%'
                    OR u.employee_no LIKE '%' || #{keyword} || '%')
             </if>
            </script>
            """)
    long countOrgMembers(@Param("tenantId") long tenantId,
                         @Param("orgId") long orgId,
                         @Param("keyword") String keyword);
}
