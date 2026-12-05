package com.fenglin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fenglin.auth.entity.UserEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

@Mapper
public interface UserMapper extends BaseMapper<UserEntity> {

    @Update("""
            UPDATE hub_user SET last_login_at = now(), updated_at = now()
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int touchLastLogin(@Param("tenantId") Long tenantId, @Param("id") Long id);

    /** PLAT-22：改密/重置后递增用户令牌版本，令旧 access token 失效 */
    @Update("""
            UPDATE hub_user SET token_version = token_version + 1, updated_at = now()
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int incrementTokenVersion(@Param("tenantId") Long tenantId, @Param("id") Long id);

    /** COL-21：按租户批量取在线成员展示信息（只读、显式租户条件）。 */
    @Select("""
            <script>
            SELECT id, tenant_id, username, nickname, real_name, avatar FROM hub_user
             WHERE tenant_id = #{tenantId} AND deleted = 0
               AND id IN
               <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<UserEntity> findProfiles(@Param("tenantId") long tenantId, @Param("ids") Collection<Long> ids);

    @Select("""
            SELECT token_version FROM hub_user
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    Long findTokenVersion(@Param("tenantId") Long tenantId, @Param("id") Long id);

    /** OPEN-06 P2-1：启用/关闭登录 MFA 标记。 */
    @Update("""
            UPDATE hub_user SET mfa_enabled = #{enabled}, updated_at = now()
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int setMfaEnabled(@Param("tenantId") Long tenantId, @Param("id") Long id,
                      @Param("enabled") int enabled);

    /** OPEN-06 P2-2：任命生效/罢免时设置平台受保护账号标记，IAM 据此阻断租户侧凭据操作。 */
    @Update("""
            UPDATE hub_user
               SET platform_protected = #{protectedFlag},
                   platform_protected_at = now(),
                   updated_at = now()
             WHERE tenant_id = #{tenantId} AND id = #{id} AND deleted = 0
            """)
    int setPlatformProtected(@Param("tenantId") Long tenantId, @Param("id") Long id,
                             @Param("protectedFlag") int protectedFlag);
}
