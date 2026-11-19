package com.smartmall.agent.knowledge;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
class KnowledgeKeywordIndex {

    private static final Pattern LATIN_TOKEN = Pattern.compile("[a-z0-9_][a-z0-9_.-]*", Pattern.CASE_INSENSITIVE);
    private static final double K1 = 1.2;
    private static final double B = 0.75;

    private volatile List<IndexedDocument> documents = List.of();
    private volatile Map<String, Integer> documentFrequency = Map.of();
    private volatile double averageLength = 1;

    void synchronize(List<KnowledgeChunk> chunks) {
        List<IndexedDocument> indexed = new ArrayList<>(chunks.size());
        Map<String, Integer> frequencies = new HashMap<>();
        long totalLength = 0;
        for (KnowledgeChunk chunk : chunks) {
            List<String> tokens = tokenize(chunk.embeddingText());
            Map<String, Integer> termFrequency = new LinkedHashMap<>();
            tokens.forEach(token -> termFrequency.merge(token, 1, Integer::sum));
            new HashSet<>(tokens).forEach(token -> frequencies.merge(token, 1, Integer::sum));
            indexed.add(new IndexedDocument(chunk, Map.copyOf(termFrequency), tokens.size()));
            totalLength += tokens.size();
        }
        this.documents = List.copyOf(indexed);
        this.documentFrequency = Map.copyOf(frequencies);
        this.averageLength = indexed.isEmpty() ? 1 : Math.max(1d, (double) totalLength / indexed.size());
    }

    List<KnowledgeKeywordSearchResult> search(String query, int limit) {
        Set<String> queryTerms = new HashSet<>(tokenize(query));
        if (queryTerms.isEmpty() || documents.isEmpty()) {
            return List.of();
        }
        int documentCount = documents.size();
        return documents.stream()
                .map(document -> new KnowledgeKeywordSearchResult(
                        document.chunk(), score(document, queryTerms, documentCount)))
                .filter(result -> result.score() > 0)
                .sorted((left, right) -> {
                    int scoreOrder = Double.compare(right.score(), left.score());
                    return scoreOrder != 0 ? scoreOrder : left.chunk().id().compareTo(right.chunk().id());
                })
                .limit(Math.max(1, limit))
                .toList();
    }

    private double score(IndexedDocument document, Set<String> queryTerms, int documentCount) {
        double score = 0;
        for (String term : queryTerms) {
            int termFrequency = document.termFrequency().getOrDefault(term, 0);
            if (termFrequency == 0) {
                continue;
            }
            int matchingDocuments = documentFrequency.getOrDefault(term, 0);
            double inverseDocumentFrequency = Math.log(
                    1d + (documentCount - matchingDocuments + 0.5d) / (matchingDocuments + 0.5d));
            double lengthNormalization = termFrequency + K1 * (
                    1d - B + B * document.length() / averageLength);
            score += inverseDocumentFrequency * termFrequency * (K1 + 1d) / lengthNormalization;
        }
        return Math.round(score * 10_000d) / 10_000d;
    }

    private List<String> tokenize(String text) {
        String normalized = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        List<String> tokens = new ArrayList<>();
        Matcher matcher = LATIN_TOKEN.matcher(normalized);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }

        int[] han = normalized.codePoints()
                .filter(KnowledgeKeywordIndex::isHan)
                .toArray();
        for (int index = 0; index < han.length; index++) {
            tokens.add(new String(han, index, 1));
            if (index + 1 < han.length) {
                tokens.add(new String(han, index, 2));
            }
        }
        return List.copyOf(tokens);
    }

    private static boolean isHan(int codePoint) {
        return Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN;
    }

    private record IndexedDocument(
            KnowledgeChunk chunk,
            Map<String, Integer> termFrequency,
            int length) {
    }
}
