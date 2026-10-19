package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentKnowledgeProperties;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class LocalKnowledgeEmbeddingService {

    private static final Pattern LATIN_TOKEN = Pattern.compile("[a-z0-9_]+", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String[]> DOMAIN_CONCEPTS = domainConcepts();

    private final int dimensions;

    public LocalKnowledgeEmbeddingService(AgentKnowledgeProperties properties) {
        this.dimensions = Math.max(128, properties.getDimensions());
    }

    public float[] embed(String text) {
        float[] vector = new float[dimensions];
        String normalized = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);

        Matcher matcher = LATIN_TOKEN.matcher(normalized);
        while (matcher.find()) {
            addFeature(vector, "word:" + matcher.group(), 1.5f);
        }

        StringBuilder han = new StringBuilder();
        normalized.codePoints()
                .filter(LocalKnowledgeEmbeddingService::isHan)
                .forEach(han::appendCodePoint);
        int[] codePoints = han.toString().codePoints().toArray();
        for (int i = 0; i < codePoints.length; i++) {
            addFeature(vector, "han1:" + new String(codePoints, i, 1), 0.35f);
            if (i + 1 < codePoints.length) {
                addFeature(vector, "han2:" + new String(codePoints, i, 2), 1.25f);
            }
        }

        DOMAIN_CONCEPTS.forEach((concept, terms) -> {
            for (String term : terms) {
                if (normalized.contains(term)) {
                    addFeature(vector, "concept:" + concept, 3.0f);
                    break;
                }
            }
        });

        normalize(vector);
        return vector;
    }

    public double cosine(float[] left, float[] right) {
        if (left.length != right.length) {
            throw new IllegalArgumentException("Embedding dimensions must match");
        }
        double score = 0;
        for (int i = 0; i < left.length; i++) {
            score += left[i] * right[i];
        }
        return Math.max(0, Math.min(1, score));
    }

    private void addFeature(float[] vector, String feature, float weight) {
        int index = Math.floorMod(feature.hashCode(), vector.length);
        vector[index] += weight;
    }

    private void normalize(float[] vector) {
        double sum = 0;
        for (float value : vector) {
            sum += value * value;
        }
        if (sum == 0) {
            return;
        }
        double length = Math.sqrt(sum);
        for (int i = 0; i < vector.length; i++) {
            vector[i] /= (float) length;
        }
    }

    private static boolean isHan(int codePoint) {
        Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
        return script == Character.UnicodeScript.HAN;
    }

    private static Map<String, String[]> domainConcepts() {
        Map<String, String[]> concepts = new LinkedHashMap<>();
        concepts.put("shipping", new String[]{"配送", "物流", "发货", "送达", "运费", "签收", "shipping", "delivery"});
        concepts.put("return", new String[]{"退货", "换货", "退换", "无理由", "售后", "return", "exchange"});
        concepts.put("refund", new String[]{"退款", "退钱", "到账", "refund"});
        concepts.put("cancel", new String[]{"取消订单", "取消", "关单", "关闭订单", "cancel"});
        concepts.put("payment", new String[]{"支付", "付款", "支付方式", "payment"});
        concepts.put("account", new String[]{"账户", "账号", "密码", "登录", "安全", "account"});
        concepts.put("invoice", new String[]{"发票", "开票", "抬头", "invoice"});
        concepts.put("warranty", new String[]{"保修", "质保", "维修", "warranty"});
        return Map.copyOf(concepts);
    }
}
