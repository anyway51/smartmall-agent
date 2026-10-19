package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentKnowledgeProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

@Service
public class StoreKnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(StoreKnowledgeService.class);

    private final AgentKnowledgeProperties properties;
    private final LocalKnowledgeEmbeddingService embeddingService;
    private final PathMatchingResourcePatternResolver resourceResolver;
    private volatile List<KnowledgeChunk> chunks = List.of();

    public StoreKnowledgeService(
            AgentKnowledgeProperties properties,
            LocalKnowledgeEmbeddingService embeddingService,
            ResourceLoader resourceLoader) {
        this.properties = properties;
        this.embeddingService = embeddingService;
        this.resourceResolver = new PathMatchingResourcePatternResolver(resourceLoader);
    }

    @PostConstruct
    public void initialize() {
        if (!properties.isEnabled()) {
            log.info("SmartMall knowledge retrieval is disabled");
            return;
        }
        try {
            this.chunks = loadChunks();
            log.info("Indexed {} SmartMall knowledge chunk(s)", chunks.size());
        } catch (IOException exception) {
            this.chunks = List.of();
            log.warn("Could not load SmartMall knowledge documents; RAG will return no evidence", exception);
        }
    }

    public KnowledgeSearchResponse search(String query, Integer requestedLimit) {
        if (!properties.isEnabled() || !StringUtils.hasText(query) || chunks.isEmpty()) {
            return new KnowledgeSearchResponse(query, false, List.of());
        }

        float[] queryVector = embeddingService.embed(query);
        int limit = requestedLimit == null
                ? properties.getTopK()
                : Math.max(1, Math.min(5, requestedLimit));
        List<KnowledgeMatch> matches = chunks.stream()
                .map(chunk -> toMatch(chunk, embeddingService.cosine(queryVector, chunk.vector())))
                .filter(match -> match.score() >= properties.getMinScore())
                .sorted(Comparator.comparingDouble(KnowledgeMatch::score).reversed()
                        .thenComparing(KnowledgeMatch::source)
                        .thenComparing(KnowledgeMatch::section))
                .limit(limit)
                .toList();
        return new KnowledgeSearchResponse(query, !matches.isEmpty(), matches);
    }

    int indexedChunkCount() {
        return chunks.size();
    }

    private List<KnowledgeChunk> loadChunks() throws IOException {
        Resource[] resources = resourceResolver.getResources(properties.getLocationPattern());
        List<KnowledgeChunk> indexed = new ArrayList<>();
        for (Resource resource : resources) {
            String source = resource.getFilename() == null ? resource.getDescription() : resource.getFilename();
            String markdown = resource.getContentAsString(StandardCharsets.UTF_8);
            for (RawChunk raw : parseMarkdown(source, markdown)) {
                String embeddingText = raw.title() + "\n" + raw.section() + "\n" + raw.content();
                indexed.add(new KnowledgeChunk(
                        contentId(source, raw.section(), raw.content()),
                        raw.title(),
                        raw.section(),
                        source,
                        raw.content(),
                        embeddingService.embed(embeddingText)));
            }
        }
        return List.copyOf(indexed);
    }

    private List<RawChunk> parseMarkdown(String source, String markdown) {
        String title = source;
        String section = "概述";
        StringBuilder body = new StringBuilder();
        List<RawChunk> parsed = new ArrayList<>();

        for (String line : markdown.replace("\r\n", "\n").split("\n")) {
            if (line.startsWith("# ")) {
                flush(parsed, title, section, body);
                title = line.substring(2).trim();
                section = "概述";
            } else if (line.startsWith("## ")) {
                flush(parsed, title, section, body);
                section = line.substring(3).trim();
            } else {
                body.append(line).append('\n');
            }
        }
        flush(parsed, title, section, body);
        return parsed;
    }

    private void flush(List<RawChunk> target, String title, String section, StringBuilder body) {
        String content = body.toString().trim();
        body.setLength(0);
        if (!StringUtils.hasText(content)) {
            return;
        }
        int maxLength = Math.max(200, properties.getMaxChunkCharacters());
        StringBuilder current = new StringBuilder();
        for (String paragraph : content.split("\\n\\s*\\n")) {
            String normalized = paragraph.trim();
            if (normalized.isEmpty()) {
                continue;
            }
            if (current.length() > 0 && current.length() + normalized.length() + 2 > maxLength) {
                target.add(new RawChunk(title, section, current.toString()));
                current.setLength(0);
            }
            if (normalized.length() > maxLength) {
                int start = 0;
                while (start < normalized.length()) {
                    int end = Math.min(normalized.length(), start + maxLength);
                    target.add(new RawChunk(title, section, normalized.substring(start, end)));
                    start = end;
                }
            } else {
                if (current.length() > 0) {
                    current.append("\n\n");
                }
                current.append(normalized);
            }
        }
        if (current.length() > 0) {
            target.add(new RawChunk(title, section, current.toString()));
        }
    }

    private KnowledgeMatch toMatch(KnowledgeChunk chunk, double score) {
        double rounded = Math.round(score * 10_000d) / 10_000d;
        return new KnowledgeMatch(
                chunk.title(),
                chunk.section(),
                chunk.source(),
                chunk.content(),
                rounded);
    }

    private String contentId(String source, String section, String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((source + '\n' + section + '\n' + content)
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private record RawChunk(String title, String section, String content) {
    }
}
