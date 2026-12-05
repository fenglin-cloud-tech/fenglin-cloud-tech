package com.fenglin.search.embedding;

import com.fenglin.search.config.SearchEmbeddingProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * PLAT-26 二期：离线确定性向量化实现（默认，dev/test 用）。
 *
 * <p>这不是语义模型：它以“CJK 单字 + 相邻二元组 + 拉丁词”为特征，做领域同义词归一后
 * 用特征哈希落到固定维度并 L2 归一。目的是在没有外部模型时也能跑通
 * “建向量 → knn 召回 → 融合排序 → 降级”全链路，并保证可复现。
 * 生产语义召回请切换 {@code provider=http} 指向真实 embedding 模型。
 */
@Component
@ConditionalOnProperty(prefix = "fenglin.search.embedding", name = "provider",
        havingValue = "local", matchIfMissing = true)
public class LocalHashEmbeddingProvider implements EmbeddingProvider {

    private static final Map<String, String> SYNONYMS = buildSynonyms(new String[][]{
            {"差旅", "出行", "出差", "旅行"},
            {"报销", "费用", "开支", "花费"},
            {"标准", "上限", "限额", "额度"},
            {"审批", "审核", "核准", "批准", "签批"},
            {"请假", "休假", "假期", "年假"},
            {"薪资", "工资", "薪酬", "薪水"},
            {"采购", "购买", "采买", "购置"},
            {"合同", "协议", "合约"},
            {"发票", "票据", "凭据"},
            {"预算", "测算", "额度"},
            {"培训", "学习", "进修"},
            {"入职", "报到"},
            {"离职", "辞职"},
            {"考勤", "打卡", "出勤"},
            {"加班", "延时"},
            {"项目", "工程"},
            {"客户", "顾客", "甲方"},
            {"供应商", "厂商", "供方"},
            {"库存", "仓储", "存货"},
            {"安全", "保密", "合规"},
            {"绩效", "考核"},
            {"招聘", "招募"},
            {"权限", "授权"},
            {"部署", "上线", "发布"},
            {"检索", "搜索", "查找"},
            {"向量", "嵌入"}
    });

    private static final float CANONICAL_WEIGHT = 1.2f;

    private final SearchEmbeddingProperties properties;
    private final EmbeddingMeter embeddingMeter;

    public LocalHashEmbeddingProvider(SearchEmbeddingProperties properties, EmbeddingMeter embeddingMeter) {
        this.properties = properties;
        this.embeddingMeter = embeddingMeter;
    }

    @Override
    public boolean isEnabled() {
        return properties.isEnabled();
    }

    @Override
    public int dimensions() {
        return properties.getDimensions();
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (!isEnabled() || texts == null) {
            return List.of();
        }
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (String text : texts) {
            vectors.add(vectorize(text == null ? "" : text));
        }
        // 本地占位实现没有上游 usage，按字符估算并标注 ESTIMATED
        embeddingMeter.record(properties.getModel(), texts, null);
        return vectors;
    }

    float[] vectorize(String text) {
        float[] vector = new float[Math.max(properties.getDimensions(), 1)];
        for (String token : tokenize(text)) {
            addHashed(vector, token, 1f);
            String canonical = SYNONYMS.get(token);
            if (canonical != null) {
                addHashed(vector, "c:" + canonical, CANONICAL_WEIGHT);
            }
        }
        return normalize(vector);
    }

    private List<String> tokenize(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> tokens = new ArrayList<>();
        StringBuilder cjkRun = new StringBuilder();
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < lower.length(); ) {
            int codePoint = lower.codePointAt(i);
            i += Character.charCount(codePoint);
            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN) {
                flushWord(word, tokens);
                cjkRun.appendCodePoint(codePoint);
            } else if (Character.isLetterOrDigit(codePoint)) {
                flushCjk(cjkRun, tokens);
                word.appendCodePoint(codePoint);
            } else {
                flushCjk(cjkRun, tokens);
                flushWord(word, tokens);
            }
        }
        flushCjk(cjkRun, tokens);
        flushWord(word, tokens);
        return tokens;
    }

    private void flushCjk(StringBuilder run, List<String> tokens) {
        if (run.length() == 0) {
            return;
        }
        for (int i = 0; i < run.length(); i++) {
            tokens.add(String.valueOf(run.charAt(i)));
            if (i + 1 < run.length()) {
                tokens.add(run.substring(i, i + 2));
            }
        }
        run.setLength(0);
    }

    private void flushWord(StringBuilder word, List<String> tokens) {
        if (word.length() > 0) {
            tokens.add(word.toString());
            word.setLength(0);
        }
    }

    private void addHashed(float[] vector, String token, float weight) {
        byte[] bytes = token.getBytes(StandardCharsets.UTF_8);
        int hash = 0x811c9dc5;
        for (byte value : bytes) {
            hash ^= (value & 0xff);
            hash *= 0x01000193;
        }
        int index = Math.floorMod(hash, vector.length);
        float sign = ((hash >>> 1) & 1) == 0 ? 1f : -1f;
        vector[index] += sign * weight;
    }

    private float[] normalize(float[] vector) {
        double norm = 0d;
        for (float value : vector) {
            norm += value * value;
        }
        if (norm <= 0d) {
            return vector;
        }
        float scale = (float) (1d / Math.sqrt(norm));
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= scale;
        }
        return vector;
    }

    private static Map<String, String> buildSynonyms(String[][] groups) {
        Map<String, String> map = new HashMap<>();
        for (String[] group : groups) {
            String canonical = group[0];
            for (String alias : group) {
                map.putIfAbsent(alias, canonical);
            }
        }
        return Map.copyOf(map);
    }
}
