package com.fenglin.cloud.search.service;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.fenglin.cloud.search.dto.SearchFilters;

/**
 * 四层 ACL 的 SQL 收敛器：所有检索（结果、联想、聚合、计数）都必须经过同一构建器，
 * 保证过滤条件在数据库侧生效，而不是“先查后过滤”。
 */
public final class SearchAclSql {

    private SearchAclSql() {
    }

    /**
     * 统一搜索记录，作为统一搜索域内部传递的数据载体。
     */
    public record Predicate(String where, List<Object> params) {
    }

    /**
     * 构建相关数据，入参依次为访问控制、types 入参、filters 入参。
     *
     * @param acl 访问控制
     *
     * @param types types 入参
     *
     * @param filters filters 入参
     *
     * @return 相关数据
     */
    public static Predicate build(SearchAcl acl, Collection<String> types, SearchFilters filters) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(acl.tenantId() == null ? "" : acl.tenantId());

        // fail-closed：任何一层缺失直接 0 行，不区分“无数据”和“无权限”，避免探测
        if (!acl.usable()) {
            where.append(" AND 1 = 0");
            return new Predicate(where.toString(), params);
        }

        where.append(" AND deleted = FALSE");

        // 第 2 层：已订阅单元
        where.append(" AND unit_code IN (").append(placeholders(acl.units().size())).append(')');
        params.addAll(acl.units());

        // 第 4 层：权限码（平台运维在同一租户内仍受单元约束，但不受业务权限码限制）
        if (!acl.platformAdmin()) {
            where.append(" AND (permission_code IS NULL OR permission_code = ''"
                    + " OR permission_code IN (").append(placeholders(acl.permissions().size()))
                    .append("))");
            params.addAll(acl.permissions());
        }

        // 第 3 层：数据范围（组织路径前缀 / 本人 / 指定组织 / 明确授权对象）
        appendDataScope(where, params, acl);

        if (types != null && !types.isEmpty()) {
            where.append(" AND doc_type IN (").append(placeholders(types.size())).append(')');
            params.addAll(types);
        }

        if (filters != null) {
            if (filters.status() != null && !filters.status().isEmpty()) {
                where.append(" AND status IN (").append(placeholders(filters.status().size()))
                        .append(')');
                params.addAll(filters.status());
            }
            if (filters.ownerId() != null) {
                where.append(" AND owner_id = ?");
                params.add(filters.ownerId());
            }
            if (filters.unitCode() != null) {
                where.append(" AND unit_code = ?");
                params.add(filters.unitCode());
            }
            if (filters.orgId() != null) {
                where.append(" AND org_id = ?");
                params.add(filters.orgId());
            }
            if (filters.appId() != null) {
                where.append(" AND app_id = ?");
                params.add(filters.appId());
            }
            if (filters.tags() != null) {
                for (String tag : filters.tags()) {
                    // tags 以 ,a,b, 形式存储，百分号两侧加逗号保证整词匹配
                    where.append(" AND LOWER(tags) LIKE ? ESCAPE '\\'");
                    params.add("%," + SearchText.escapeLike(tag.toLowerCase()) + ",%");
                }
            }
            if (filters.dateFrom() != null) {
                where.append(" AND doc_updated_at >= ?");
                params.add(Timestamp.from(filters.dateFrom()));
            }
            if (filters.dateTo() != null) {
                where.append(" AND doc_updated_at <= ?");
                params.add(Timestamp.from(filters.dateTo()));
            }
            if (filters.amountMin() != null) {
                where.append(" AND amount >= ?");
                params.add(filters.amountMin());
            }
            if (filters.amountMax() != null) {
                where.append(" AND amount <= ?");
                params.add(filters.amountMax());
            }
        }
        return new Predicate(where.toString(), params);
    }

    private static void appendDataScope(StringBuilder where, List<Object> params, SearchAcl acl) {
        SearchAcl.Scope scope = acl.dataScope() == null ? SearchAcl.Scope.NONE : acl.dataScope();
        if (scope == SearchAcl.Scope.ALL) {
            return;
        }
        String clause;
        switch (scope) {
            case SELF -> {
                if (acl.userId() == null || acl.userId().isBlank()) {
                    clause = "1 = 0";
                } else {
                    clause = "owner_id = ?";
                    params.add(acl.userId());
                }
            }
            case ORG -> {
                if (acl.orgId() != null && !acl.orgId().isBlank()) {
                    clause = "(org_id = ? OR org_path = ?)";
                    params.add(acl.orgId());
                    params.add(acl.orgPath());
                } else {
                    clause = "org_path = ?";
                    params.add(acl.orgPath());
                }
            }
            case ORG_SUB -> {
                clause = "org_path LIKE ? ESCAPE '\\'";
                params.add(SearchText.escapeLike(acl.orgPath()) + "%");
            }
            case SPECIFIED -> {
                StringBuilder prefixes = new StringBuilder("(");
                for (int i = 0; i < acl.orgPaths().size(); i++) {
                    if (i > 0) {
                        prefixes.append(" OR ");
                    }
                    prefixes.append("org_path LIKE ? ESCAPE '\\'");
                    params.add(SearchText.escapeLike(acl.orgPaths().get(i)) + "%");
                }
                prefixes.append(")");
                clause = prefixes.toString();
            }
            default -> clause = "1 = 0";
        }
        if (!acl.docGrants().isEmpty()) {
            clause = "(" + clause + " OR doc_id IN ("
                    + placeholders(acl.docGrants().size()) + "))";
            params.addAll(acl.docGrants());
        }
        where.append(" AND ").append(clause);
    }

    /**
     * 处理相关数据，入参依次为count 入参。
     *
     * @param count count 入参
     *
     * @return 相关数据
     */
    public static String placeholders(int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append('?');
        }
        return builder.toString();
    }
}
