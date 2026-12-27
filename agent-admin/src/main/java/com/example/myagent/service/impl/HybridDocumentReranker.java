package com.example.myagent.service.impl;

import com.example.myagent.config.RerankProperties;
import com.example.myagent.service.DocumentReranker;
import com.example.myagent.service.RagService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 混合重排：向量语义分 + 词法命中分加权融合。
 * <p>
 * 为什么需要它：bge-m3 这类双塔 Embedding 擅长语义泛化，但对数字、金额、编号等
 * 精确条件不敏感（例如「住宿标准不超过 600 元」可能召回含「500 元」的片段）。
 * 先由向量库高召回 Top-K，再用词法命中对关键数字/专有词加权重排，
 * 无需额外下载 Cross-Encoder 模型即可明显提升引用准确率。
 * <p>
 * 融合公式：rerankScore = semanticWeight * semantic + lexicalWeight * lexical
 */
@Component
@RequiredArgsConstructor
public class HybridDocumentReranker implements DocumentReranker {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("[0-9]+(?:[.,][0-9]+)?|[a-zA-Z]+|[\\u4e00-\\u9fff]+");
    private static final String STOP_CHARS = "的了是在和与不有为对每多少什么如何请问一下可以吗个元条";

    private final RerankProperties properties;

    @Override
    public List<RagService.SearchHit> rerank(String query, List<RagService.SearchHit> candidates, int limit) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        if (!properties.isEnabled()) {
            return candidates.stream().limit(limit).toList();
        }
        Map<String, Double> weightedTokens = extractTokens(query);
        double totalWeight = weightedTokens.values().stream().mapToDouble(Double::doubleValue).sum();
        double semanticWeight = properties.getSemanticWeight();
        double lexicalWeight = properties.getLexicalWeight();
        double weightSum = semanticWeight + lexicalWeight;
        if (weightSum <= 0) {
            weightSum = 1.0;
        }

        List<RagService.SearchHit> reranked = new ArrayList<>(candidates.size());
        for (RagService.SearchHit hit : candidates) {
            String content = hit.content() == null ? "" : hit.content().toLowerCase(Locale.ROOT);
            double matched = 0D;
            for (Map.Entry<String, Double> entry : weightedTokens.entrySet()) {
                if (content.contains(entry.getKey())) {
                    matched += entry.getValue();
                }
            }
            double lexical = totalWeight > 0 ? matched / totalWeight : 0D;
            double semantic = Math.max(0D, Math.min(1D, hit.score()));
            double finalScore = (semanticWeight * semantic + lexicalWeight * lexical) / weightSum;
            reranked.add(new RagService.SearchHit(
                    hit.segmentId(), hit.documentId(), hit.content(), hit.score(), finalScore));
        }

        reranked.sort(Comparator.comparingDouble(RagService.SearchHit::rerankScore).reversed()
                .thenComparing(Comparator.comparingDouble(RagService.SearchHit::score).reversed()));
        return reranked.stream().limit(limit).toList();
    }

    @Override
    public String describe() {
        return properties.isEnabled()
                ? String.format(Locale.ROOT, "HybridReranker(semantic=%.2f, lexical=%.2f)",
                        properties.getSemanticWeight(), properties.getLexicalWeight())
                : "disabled";
    }

    /** 提取带权重的查询词：数字/英文 1.6 倍，中文 2-gram 1.0 倍，去停用字 */
    private Map<String, Double> extractTokens(String query) {
        Map<String, Double> tokens = new LinkedHashMap<>();
        if (query == null || query.isBlank()) {
            return tokens;
        }
        Matcher matcher = TOKEN_PATTERN.matcher(query.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String part = matcher.group();
            if (part.matches("[0-9.,]+|[a-z]+")) {
                tokens.putIfAbsent(part, 1.6D);
                continue;
            }
            StringBuilder clean = new StringBuilder();
            for (int i = 0; i < part.length(); i++) {
                char ch = part.charAt(i);
                if (STOP_CHARS.indexOf(ch) < 0) {
                    clean.append(ch);
                }
            }
            String cjk = clean.toString();
            if (cjk.length() == 1) {
                tokens.putIfAbsent(cjk, 1.0D);
            } else {
                for (int i = 0; i + 1 < cjk.length(); i++) {
                    tokens.putIfAbsent(cjk.substring(i, i + 2), 1.0D);
                }
            }
        }
        return tokens;
    }
}
