package com.fenglin.cloud.search.service.impl;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.search.dao.SearchRepository;
import com.fenglin.cloud.search.dto.SearchDtos;
import com.fenglin.cloud.search.dto.SearchFilters;
import com.fenglin.cloud.search.service.SearchAclSql;
import com.fenglin.cloud.search.service.SearchBackend;
import com.fenglin.cloud.search.service.SearchText;

/**
 * 默认检索后端：PostgreSQL 全文检索。
 *
 * <p>中文分词不依赖 zhparser/pg_jieba：写入时应用侧生成二元组 {@code title_tokens}，
 * 查询用 {@code to_tsvector('simple', ...) @@ plainto_tsquery('simple', ...)} 命中，
 * PostgreSQL 侧由 V101 的表达式 GIN 索引加速。H2（本地/测试）退化为 LIKE 匹配，
 * 语义一致（同样强制注入四层 ACL），仅相关性排序能力弱于 PostgreSQL。</p>
 */
@Component
@ConditionalOnProperty(name = "fl.search.backend", havingValue = "postgres", matchIfMissing = true)
public class PostgresSearchBackend implements SearchBackend {

    private static final String COLUMNS = """
            doc_id, doc_type, title, summary, body_text, keywords, app_id, app_name, owner_id,
            org_id, status, tags, url, doc_updated_at, amount
            """;

    private static final int MAX_TERMS = 8;

    private final JdbcTemplate jdbc;
    private volatile Boolean postgres;

    public PostgresSearchBackend(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Hits search(Criteria criteria) {
        StringBuilder where = new StringBuilder();
        List<Object> params = new ArrayList<>();
        SearchAclSql.Predicate acl = SearchAclSql.build(criteria.acl(), criteria.types(),
                criteria.filters());
        where.append(acl.where());
        params.addAll(acl.params());
        if (criteria.updatedAfter() != null) {
            where.append(" AND doc_updated_at >= ?");
            params.add(Timestamp.from(criteria.updatedAfter()));
        }
        String queryText = criteria.query() == null ? "" : criteria.query().trim();
        List<String> terms = criteria.terms() == null ? List.of() : criteria.terms();
        appendTextPredicate(where, params, queryText, terms, criteria.titleOnly());

        long total = countWhere(where.toString(), params);
        int totalInt = (int) Math.min(Integer.MAX_VALUE, total);
        if (totalInt == 0) {
            return new Hits(List.of(), 0);
        }

        List<Object> pageParams = new ArrayList<>();
        String orderBy;
        String selectExtras = "";
        boolean useRank = isPostgres() && criteria.sort() == Sort.RELEVANCE
                && !queryText.isBlank() && !useLikeFallback(terms);
        if (useRank) {
            String rankQuery = String.join(" ", terms.isEmpty() ? List.of(queryText) : terms);
            selectExtras = ", ts_rank(" + vectorExpression(criteria.titleOnly()) + ","
                    + " plainto_tsquery('simple', ?)) AS rank";
            pageParams.add(rankQuery);
            orderBy = " ORDER BY rank DESC, doc_updated_at DESC, doc_id";
        } else if (criteria.sort() == Sort.CREATED_DESC) {
            orderBy = " ORDER BY doc_created_at DESC, doc_updated_at DESC, doc_id";
        } else {
            orderBy = " ORDER BY doc_updated_at DESC, doc_id";
        }
        pageParams.addAll(params);
        pageParams.add(criteria.limit());
        pageParams.add(criteria.offset());

        List<SearchDtos.SearchHit> items = jdbc.query(
                "SELECT " + COLUMNS + selectExtras + " FROM search_document" + where + orderBy
                        + " LIMIT ? OFFSET ?",
                (rs, i) -> {
                    String title = rs.getString("title");
                    String summary = rs.getString("summary");
                    String body = rs.getString("body_text");
                    String keywords = rs.getString("keywords");
                    double score = useRank ? rs.getDouble("rank")
                            : SearchText.score(title, keywords, summary, body, terms);
                    List<String> highlights = new ArrayList<>();
                    String summarySnippet = SearchText.snippet(summary, terms, 120);
                    if (!summarySnippet.isBlank()) {
                        highlights.add(SearchText.highlight(summarySnippet, terms));
                    }
                    String bodySnippet = SearchText.snippet(body, terms, 140);
                    if (!bodySnippet.isBlank()) {
                        highlights.add(SearchText.highlight(bodySnippet, terms));
                    }
                    List<String> tags = SearchRepository.split(rs.getString("tags"));
                    return new SearchDtos.SearchHit(
                            rs.getString("doc_type"), rs.getString("doc_id"), title,
                            SearchText.highlight(title, terms), summary,
                            List.copyOf(highlights), rs.getString("app_id"),
                            rs.getString("app_name"), rs.getString("owner_id"),
                            rs.getString("org_id"), rs.getString("status"),
                            iso(rs.getTimestamp("doc_updated_at")),
                            Math.round(score * 1000.0) / 1000.0, rs.getString("url"),
                            tags.size() > 3 ? List.copyOf(tags.subList(0, 3)) : tags);
                }, pageParams.toArray());

        if (!useRank && criteria.sort() == Sort.RELEVANCE) {
            items = items.stream()
                    .sorted((a, b) -> Double.compare(b.score(), a.score()))
                    .toList();
        }
        return new Hits(items, totalInt);
    }

    @Override
    public List<SearchDtos.SuggestItem> suggest(Suggest criteria) {
        if (!criteria.acl().usable()) {
            return List.of();
        }
        SearchAclSql.Predicate acl = SearchAclSql.build(criteria.acl(), criteria.types(),
                SearchFilters.EMPTY);
        String prefix = SearchText.escapeLike(criteria.query().trim().toLowerCase(Locale.ROOT)) + "%";
        List<Object> params = new ArrayList<>(acl.params());
        params.add(prefix);
        params.add(prefix);
        params.add(criteria.limit());
        StringBuilder sql = new StringBuilder("SELECT title AS text, doc_type AS type,"
                + " COUNT(*) AS cnt FROM search_document" + acl.where()
                + " AND (LOWER(title) LIKE ? ESCAPE '\\' OR LOWER(doc_id) LIKE ? ESCAPE '\\')"
                + " AND title IS NOT NULL GROUP BY title, doc_type"
                + " ORDER BY cnt DESC, title LIMIT ?");
        List<SearchDtos.SuggestItem> items = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        jdbc.query(sql.toString(), rs -> {
            String text = rs.getString("text");
            if (text != null && seen.add(text)) {
                items.add(new SearchDtos.SuggestItem(text, rs.getString("type"),
                        rs.getInt("cnt")));
            }
        }, params.toArray());

        // 历史热词（只按租户聚合词频，不记录用户身份）
        jdbc.query("""
                        SELECT term, hit_count FROM search_suggest_term
                        WHERE tenant_id = ? AND LOWER(term) LIKE ? ESCAPE '\\'
                        ORDER BY hit_count DESC, term LIMIT ?
                        """,
                rs -> {
                    String term = rs.getString("term");
                    if (term != null && seen.add(term) && items.size() < criteria.limit()) {
                        items.add(new SearchDtos.SuggestItem(term, "", (int) rs.getLong("hit_count")));
                    }
                }, criteria.acl().tenantId(), prefix, criteria.limit());
        return items.size() > criteria.limit() ? items.subList(0, criteria.limit()) : items;
    }

    @Override
    public FacetResult facets(Facet criteria) {
        StringBuilder where = new StringBuilder();
        List<Object> params = new ArrayList<>();
        SearchAclSql.Predicate acl = SearchAclSql.build(criteria.acl(), criteria.types(),
                criteria.filters());
        where.append(acl.where());
        params.addAll(acl.params());
        appendTextPredicate(where, params, "", criteria.terms(), false);

        int total = (int) Math.min(Integer.MAX_VALUE, countWhere(where.toString(), params));
        Map<String, List<SearchDtos.FacetItem>> facets = new LinkedHashMap<>();
        for (String field : criteria.fields()) {
            facets.put(field, facet(field, where.toString(), params));
        }
        return new FacetResult(total, facets);
    }

    private List<SearchDtos.FacetItem> facet(String field, String where, List<Object> params) {
        if ("tags".equals(field)) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            jdbc.query("SELECT tags FROM search_document" + where + " LIMIT 5000",
                    rs -> {
                        for (String tag : SearchRepository.split(rs.getString("tags"))) {
                            counts.merge(tag, 1, Integer::sum);
                        }
                    }, params.toArray());
            return counts.entrySet().stream()
                    .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                    .limit(20)
                    .map(entry -> new SearchDtos.FacetItem(entry.getKey(), entry.getValue()))
                    .toList();
        }
        String expression = switch (field) {
            case "type" -> "doc_type";
            case "appId" -> "app_id";
            case "status" -> "status";
            case "ownerId" -> "owner_id";
            case "updatedMonth" -> isPostgres()
                    ? "TO_CHAR(doc_updated_at, 'YYYY-MM')"
                    : "FORMATDATETIME(doc_updated_at, 'yyyy-MM')";
            default -> null;
        };
        if (expression == null) {
            return List.of();
        }
        return jdbc.query("SELECT " + expression + " AS v, COUNT(*) AS cnt"
                        + " FROM search_document" + where
                        + " AND " + expression + " IS NOT NULL"
                        + " GROUP BY " + expression + " ORDER BY cnt DESC, v LIMIT 20",
                (rs, i) -> new SearchDtos.FacetItem(rs.getString("v"), rs.getInt("cnt")),
                params.toArray());
    }

    @Override
    public long count(String tenantId, String type) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM search_document WHERE tenant_id = ?");
        params.add(tenantId);
        if (type != null && !type.isBlank()) {
            sql.append(" AND doc_type = ?");
            params.add(type);
        }
        Long count = jdbc.queryForObject(sql.toString(), Long.class, params.toArray());
        return count == null ? 0 : count;
    }

    // ---------------------------------------------------------------- 内部

    private long countWhere(String where, List<Object> params) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM search_document" + where,
                Long.class, params.toArray());
        return count == null ? 0 : count;
    }

    private void appendTextPredicate(StringBuilder where, List<Object> params, String queryText,
                                     List<String> terms, boolean titleOnly) {
        if (queryText == null || queryText.isBlank()) {
            if (terms == null || terms.isEmpty()) {
                return;
            }
        }
        List<String> effective = (terms == null || terms.isEmpty())
                ? List.of(queryText.trim()) : terms;
        if (effective.isEmpty()) {
            return;
        }
        if (!isPostgres() || useLikeFallback(effective)) {
            String expression = titleOnly
                    ? "LOWER(COALESCE(title, '') || ' ' || doc_id)"
                    : "LOWER(COALESCE(title, '') || ' ' || COALESCE(summary, '') || ' '"
                    + " || COALESCE(body_text, '') || ' ' || COALESCE(keywords, '')"
                    + " || ' ' || doc_id)";
            int applied = 0;
            for (String term : effective) {
                if (applied >= MAX_TERMS) {
                    break;
                }
                where.append(" AND ").append(expression).append(" LIKE ? ESCAPE '\\'");
                params.add("%" + SearchText.escapeLike(term.toLowerCase(Locale.ROOT)) + "%");
                applied++;
            }
            return;
        }
        where.append(" AND ").append(vectorExpression(titleOnly))
                .append(" @@ plainto_tsquery('simple', ?)");
        params.add(String.join(" ", effective));
    }

    private static String vectorExpression(boolean titleOnly) {
        return titleOnly
                ? "to_tsvector('simple', COALESCE(title_tokens, '') || ' ' || COALESCE(title, ''))"
                : "to_tsvector('simple', COALESCE(title_tokens, '') || ' ' || COALESCE(summary, '')"
                + " || ' ' || COALESCE(body_text, ''))";
    }

    /**
     * 单字中文无法形成二元组，PostgreSQL 的 simple 分词会漏召回，此时退回 LIKE（仍是数据库侧过滤）。
     */
    private static boolean useLikeFallback(List<String> terms) {
        for (String term : terms) {
            if (term != null && term.length() == 1
                    && term.codePointAt(0) >= 0x4e00 && term.codePointAt(0) <= 0x9fff) {
                return true;
            }
        }
        return false;
    }

    private boolean isPostgres() {
        Boolean cached = postgres;
        if (cached == null) {
            boolean detected = false;
            try (Connection connection = jdbc.getDataSource().getConnection()) {
                detected = connection.getMetaData().getDatabaseProductName()
                        .toLowerCase(Locale.ROOT).contains("postgresql");
            } catch (SQLException ignored) {
                // 探测失败按通用 LIKE 处理，保证可用性
            }
            cached = detected;
            postgres = cached;
        }
        return cached;
    }

    private static String iso(Timestamp timestamp) {
        Instant instant = timestamp == null ? null : timestamp.toInstant();
        return instant == null ? null : instant.toString();
    }
}
