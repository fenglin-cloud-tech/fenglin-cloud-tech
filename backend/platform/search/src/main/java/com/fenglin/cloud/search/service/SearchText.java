package com.fenglin.cloud.search.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 轻量文本分析：零外部依赖的中文二元组 + 拉丁词切分，写入 title_tokens，
 * 供 PostgreSQL 表达式 GIN 索引（to_tsvector('simple', ...)）做全文检索。
 *
 * <p>说明：IK/pinyin 分析器属于 OpenSearch 适配器能力；内置实现只保证关键词召回，
 * 拼音全拼/首字母通过 {@link SearchBackend} 的 OpenSearch 适配器提供。</p>
 */
public final class SearchText {

    private static final Pattern LATIN = Pattern.compile("[a-z0-9][a-z0-9_\\-./]*");
    private static final Pattern CJK = Pattern.compile("[\\u4e00-\\u9fff]+");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final int TOKEN_LIMIT = 3900;

    private SearchText() {
    }

    /**
     * 归一化相关数据，入参依次为text 入参。
     *
     * @param text text 入参
     *
     * @return 相关数据
     */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.replace('\u00a0', ' ').trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 处理相关数据，入参依次为text 入参。
     *
     * @param text text 入参
     *
     * @return 相关数据
     */
    public static String plain(String text) {
        return text == null ? "" : HTML_TAG.matcher(text).replaceAll(" ");
    }

    /** 索引分析：拉丁词（编码/单号/英文）+ 中文二元组（1 字保留单字）。 */
    public static String tokens(String text) {
        String normalized = normalize(plain(text));
        if (normalized.isEmpty()) {
            return "";
        }
        Set<String> out = new LinkedHashSet<>();
        Matcher latin = LATIN.matcher(normalized);
        while (latin.find()) {
            out.add(latin.group());
        }
        Matcher cjk = CJK.matcher(normalized);
        while (cjk.find()) {
            String run = cjk.group();
            if (run.length() == 1) {
                out.add(run);
            } else {
                for (int i = 0; i + 2 <= run.length(); i++) {
                    out.add(run.substring(i, i + 2));
                }
                if (run.length() <= 6) {
                    out.add(run);
                }
            }
        }
        StringBuilder builder = new StringBuilder();
        for (String token : out) {
            if (builder.length() + token.length() + 1 > TOKEN_LIMIT) {
                break;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(token);
        }
        return builder.toString();
    }

    /**
     * 查询相关数据，入参依次为查询。
     *
     * @param query 查询
     *
     * @return 相关数据
     */
    public static List<String> queryTerms(String query) {
        List<String> terms = new ArrayList<>();
        if (query == null) {
            return terms;
        }
        String cleaned = query.replace("\"", " ").trim();
        for (String token : tokens(cleaned).split(" ")) {
            if (!token.isBlank()) {
                terms.add(token);
            }
        }
        if (terms.isEmpty() && !cleaned.isBlank()) {
            terms.add(cleaned.toLowerCase(Locale.ROOT));
        }
        return terms;
    }

    /** 拼音字段占位：内置后端只保留标题中的编码/英文，拼音由 OpenSearch 分析器负责。 */
    public static String latinTokens(String text) {
        String normalized = normalize(plain(text));
        Set<String> out = new LinkedHashSet<>();
        Matcher latin = LATIN.matcher(normalized);
        while (latin.find()) {
            out.add(latin.group());
        }
        return String.join(" ", out);
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String escapeLike(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    /**
     * 高亮：先定位纯文本命中区间，再转义输出，避免高亮标签被 HTML 注入利用。
     * 最多高亮 3 处，标签固定为 em 元素。
     */
    public static String highlight(String text, List<String> terms) {
        String source = plain(text);
        if (source.isEmpty() || terms == null || terms.isEmpty()) {
            return escapeHtml(source);
        }
        String lowered = source.toLowerCase(Locale.ROOT);
        List<int[]> spans = new ArrayList<>();
        for (String term : terms) {
            if (term == null || term.isBlank() || spans.size() >= 3) {
                continue;
            }
            String needle = term.toLowerCase(Locale.ROOT);
            int from = 0;
            while (spans.size() < 3) {
                int index = lowered.indexOf(needle, from);
                if (index < 0) {
                    break;
                }
                int end = index + needle.length();
                if (!overlaps(spans, index, end)) {
                    spans.add(new int[]{index, end});
                }
                from = end;
            }
        }
        if (spans.isEmpty()) {
            return escapeHtml(source);
        }
        spans.sort((a, b) -> Integer.compare(a[0], b[0]));
        StringBuilder builder = new StringBuilder();
        int cursor = 0;
        for (int[] span : spans) {
            builder.append(escapeHtml(source.substring(cursor, span[0])));
            builder.append("<em>").append(escapeHtml(source.substring(span[0], span[1])))
                    .append("</em>");
            cursor = span[1];
        }
        builder.append(escapeHtml(source.substring(cursor)));
        return builder.toString();
    }

    /** 摘要片段：截取首个命中词前后文本，附省略号。 */
    public static String snippet(String text, List<String> terms, int maxLength) {
        String source = plain(text);
        if (source.isEmpty()) {
            return "";
        }
        String lowered = source.toLowerCase(Locale.ROOT);
        int hit = -1;
        for (String term : terms) {
            if (term != null && !term.isBlank()) {
                hit = lowered.indexOf(term.toLowerCase(Locale.ROOT));
                if (hit >= 0) {
                    break;
                }
            }
        }
        if (hit < 0 || source.length() <= maxLength) {
            return source.length() <= maxLength ? source : source.substring(0, maxLength) + "…";
        }
        int start = Math.max(0, hit - maxLength / 3);
        int end = Math.min(source.length(), start + maxLength);
        String value = source.substring(start, end);
        return (start > 0 ? "…" : "") + value + (end < source.length() ? "…" : "");
    }

    /** 相关度打分：标题权重 3、关键词 2、摘要 1.5、正文 1，命中次数取对数避免长文膨胀。 */
    public static double score(String title, String keywords, String summary, String body,
                               List<String> terms) {
        if (terms == null || terms.isEmpty()) {
            return 0.0;
        }
        double score = 0;
        score += 3.0 * hits(title, terms);
        score += 2.0 * hits(keywords, terms);
        score += 1.5 * hits(summary, terms);
        score += 1.0 * hits(body, terms);
        return Math.round(score * 1000.0) / 1000.0;
    }

    private static int hits(String text, List<String> terms) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        String lowered = text.toLowerCase(Locale.ROOT);
        int count = 0;
        for (String term : terms) {
            if (term != null && !term.isBlank()) {
                int from = 0;
                while (true) {
                    int index = lowered.indexOf(term.toLowerCase(Locale.ROOT), from);
                    if (index < 0) {
                        break;
                    }
                    count++;
                    from = index + term.length();
                }
            }
        }
        return Math.min(count, 9);
    }

    private static boolean overlaps(List<int[]> spans, int start, int end) {
        for (int[] span : spans) {
            if (start < span[1] && end > span[0]) {
                return true;
            }
        }
        return false;
    }
}
