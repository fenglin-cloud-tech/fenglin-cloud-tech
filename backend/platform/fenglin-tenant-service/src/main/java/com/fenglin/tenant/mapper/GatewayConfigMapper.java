package com.fenglin.tenant.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 网关路由与灰度/限流规则（平台级配置，tenant_id 固定 0，无 RLS）。
 * jsonb 字段统一以 ::text 读出、CAST(? AS jsonb) 写入，避免驱动类型差异。
 */
@Mapper
public interface GatewayConfigMapper {

    // ---------- 路由 ----------

    @Select("""
            SELECT id, route_id, uri, predicates::text AS predicates, filters::text AS filters,
                   sort_order, enabled, status, published_config::text AS published_config,
                   previous_config::text AS previous_config, published_at, published_by,
                   published_version, created_at, updated_at
              FROM hub_gw_route
             WHERE deleted = 0
             ORDER BY sort_order, id
            """)
    List<Map<String, Object>> findRoutes();

    @Select("""
            SELECT id, route_id, uri, predicates::text AS predicates, filters::text AS filters,
                   sort_order, enabled, status, published_config::text AS published_config,
                   previous_config::text AS previous_config, published_at, published_by,
                   published_version, created_at, updated_at
              FROM hub_gw_route
             WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> findRoute(@Param("id") long id);

    @Select("""
            SELECT id FROM hub_gw_route WHERE route_id = #{routeId} AND deleted = 0
            """)
    Long findRouteIdByRouteId(@Param("routeId") String routeId);

    @Insert("""
            INSERT INTO hub_gw_route (id, tenant_id, route_id, uri, predicates, filters, sort_order,
                                      enabled, status, published_version, created_by, created_at,
                                      updated_by, updated_at, deleted, version)
            VALUES (#{id}, 0, #{routeId}, #{uri}, CAST(#{predicates} AS jsonb), CAST(#{filters} AS jsonb),
                    #{sortOrder}, #{enabled}, 'DRAFT', 0, #{userId}, now(), #{userId}, now(), 0, 0)
            """)
    int insertRoute(@Param("id") long id,
                    @Param("routeId") String routeId,
                    @Param("uri") String uri,
                    @Param("predicates") String predicates,
                    @Param("filters") String filters,
                    @Param("sortOrder") int sortOrder,
                    @Param("enabled") int enabled,
                    @Param("userId") Long userId);

    @Update("""
            UPDATE hub_gw_route
               SET uri = #{uri}, predicates = CAST(#{predicates} AS jsonb),
                   filters = CAST(#{filters} AS jsonb), sort_order = #{sortOrder},
                   enabled = #{enabled}, updated_by = #{userId}, updated_at = now(),
                   version = version + 1
             WHERE id = #{id} AND deleted = 0
            """)
    int updateRouteDraft(@Param("id") long id,
                         @Param("uri") String uri,
                         @Param("predicates") String predicates,
                         @Param("filters") String filters,
                         @Param("sortOrder") int sortOrder,
                         @Param("enabled") int enabled,
                         @Param("userId") Long userId);

    @Update("""
            UPDATE hub_gw_route
               SET published_config = CAST(#{publishedConfig} AS jsonb),
                   previous_config = published_config,
                   status = 'PUBLISHED', published_at = #{publishedAt,jdbcType=TIMESTAMP},
                   published_by = #{userId}, updated_by = #{userId}, updated_at = now(),
                   published_version = published_version + 1, version = version + 1
             WHERE id = #{id} AND deleted = 0
            """)
    int publishRoute(@Param("id") long id,
                     @Param("publishedConfig") String publishedConfig,
                     @Param("publishedAt") Instant publishedAt,
                     @Param("userId") Long userId);

    @Update("""
            UPDATE hub_gw_route
               SET uri = #{uri}, predicates = CAST(#{predicates} AS jsonb),
                   filters = CAST(#{filters} AS jsonb), sort_order = #{sortOrder},
                   enabled = #{enabled},
                   published_config = previous_config, previous_config = NULL,
                   status = 'PUBLISHED', published_at = #{publishedAt,jdbcType=TIMESTAMP},
                   published_by = #{userId}, updated_by = #{userId}, updated_at = now(),
                   published_version = published_version + 1, version = version + 1
             WHERE id = #{id} AND deleted = 0 AND previous_config IS NOT NULL
            """)
    int rollbackRoute(@Param("id") long id,
                      @Param("uri") String uri,
                      @Param("predicates") String predicates,
                      @Param("filters") String filters,
                      @Param("sortOrder") int sortOrder,
                      @Param("enabled") int enabled,
                      @Param("publishedAt") Instant publishedAt,
                      @Param("userId") Long userId);

    @Update("""
            UPDATE hub_gw_route
               SET deleted = 1, updated_by = #{userId}, updated_at = now(), version = version + 1
             WHERE id = #{id} AND deleted = 0
            """)
    int deleteRoute(@Param("id") long id, @Param("userId") Long userId);

    // ---------- 灰度 / 限流规则 ----------

    @Select("""
            SELECT id, route_id, match_header, match_value, weight, enabled, rule_type,
                   target_uri, match_path, qps, method, created_at, updated_at
              FROM hub_gw_gray_rule
             WHERE deleted = 0
             ORDER BY rule_type, id
            """)
    List<Map<String, Object>> findRules();

    @Select("""
            SELECT id, route_id, match_header, match_value, weight, enabled, rule_type,
                   target_uri, match_path, qps, method, created_at, updated_at
              FROM hub_gw_gray_rule
             WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> findRule(@Param("id") long id);

    @Insert("""
            INSERT INTO hub_gw_gray_rule (id, tenant_id, route_id, match_header, match_value, weight,
                                          enabled, rule_type, target_uri, match_path, qps, method,
                                          created_by, created_at, updated_by, updated_at, deleted, version)
            VALUES (#{id}, 0, #{routeId}, #{matchHeader}, #{matchValue}, #{weight}, #{enabled},
                    #{ruleType}, #{targetUri}, #{matchPath}, #{qps}, #{method},
                    #{userId}, now(), #{userId}, now(), 0, 0)
            """)
    int insertRule(@Param("id") long id,
                   @Param("routeId") String routeId,
                   @Param("matchHeader") String matchHeader,
                   @Param("matchValue") String matchValue,
                   @Param("weight") int weight,
                   @Param("enabled") int enabled,
                   @Param("ruleType") String ruleType,
                   @Param("targetUri") String targetUri,
                   @Param("matchPath") String matchPath,
                   @Param("qps") Integer qps,
                   @Param("method") String method,
                   @Param("userId") Long userId);

    @Update("""
            UPDATE hub_gw_gray_rule
               SET route_id = #{routeId}, match_header = #{matchHeader}, match_value = #{matchValue},
                   weight = #{weight}, enabled = #{enabled}, rule_type = #{ruleType},
                   target_uri = #{targetUri}, match_path = #{matchPath}, qps = #{qps},
                   method = #{method}, updated_by = #{userId}, updated_at = now(), version = version + 1
             WHERE id = #{id} AND deleted = 0
            """)
    int updateRule(@Param("id") long id,
                   @Param("routeId") String routeId,
                   @Param("matchHeader") String matchHeader,
                   @Param("matchValue") String matchValue,
                   @Param("weight") int weight,
                   @Param("enabled") int enabled,
                   @Param("ruleType") String ruleType,
                   @Param("targetUri") String targetUri,
                   @Param("matchPath") String matchPath,
                   @Param("qps") Integer qps,
                   @Param("method") String method,
                   @Param("userId") Long userId);

    @Update("""
            UPDATE hub_gw_gray_rule
               SET deleted = 1, updated_by = #{userId}, updated_at = now(), version = version + 1
             WHERE id = #{id} AND deleted = 0
            """)
    int deleteRule(@Param("id") long id, @Param("userId") Long userId);
}
