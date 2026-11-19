package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentKnowledgeProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class StoreKnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(StoreKnowledgeService.class);

    private final AgentKnowledgeProperties properties;
    private final KnowledgeDocumentLoader documentLoader;
    private final KnowledgeChunker chunker;
    private final KnowledgeIndex knowledgeIndex;
    private volatile List<KnowledgeChunk> chunks = List.of();
    private volatile boolean available;

    public StoreKnowledgeService(
            AgentKnowledgeProperties properties,
            KnowledgeDocumentLoader documentLoader,
            KnowledgeChunker chunker,
            KnowledgeIndex knowledgeIndex) {
        this.properties = properties;
        this.documentLoader = documentLoader;
        this.chunker = chunker;
        this.knowledgeIndex = knowledgeIndex;
    }

    @PostConstruct
    public void initialize() {
        if (!properties.isEnabled()) {
            log.info("SmartMall knowledge retrieval is disabled");
            return;
        }
        try {
            this.chunks = loadChunks();
            knowledgeIndex.synchronize(chunks);
            this.available = true;
            log.info("Indexed {} SmartMall knowledge chunk(s) with provider {}",
                    chunks.size(), properties.getProvider());
        } catch (IOException | RuntimeException exception) {
            this.chunks = List.of();
            this.available = false;
            log.warn("Could not initialize SmartMall knowledge index; RAG will return no evidence: {}",
                    exception.getMessage());
            log.debug("SmartMall knowledge initialization failure details", exception);
        }
    }

    public KnowledgeSearchResponse search(String query, Integer requestedLimit) {
        if (!properties.isEnabled() || !available || !StringUtils.hasText(query) || chunks.isEmpty()) {
            return new KnowledgeSearchResponse(query, false, List.of());
        }

        int limit = requestedLimit == null
                ? properties.getTopK()
                : Math.max(1, Math.min(5, requestedLimit));
        try {
            List<KnowledgeMatch> matches = knowledgeIndex.search(query, limit, properties.getMinScore());
            return new KnowledgeSearchResponse(query, !matches.isEmpty(), matches);
        } catch (RuntimeException exception) {
            log.warn("SmartMall knowledge search failed; returning no evidence: {}", exception.getMessage());
            log.debug("SmartMall knowledge search failure details", exception);
            return new KnowledgeSearchResponse(query, false, List.of());
        }
    }

    public KnowledgeSearchResponse searchForEvaluation(
            String query,
            int requestedLimit,
            KnowledgeSearchStrategy strategy) {
        if (!properties.isEnabled() || !available || !StringUtils.hasText(query) || chunks.isEmpty()) {
            return new KnowledgeSearchResponse(query, false, List.of());
        }
        int limit = Math.max(1, Math.min(20, requestedLimit));
        try {
            List<KnowledgeMatch> matches = knowledgeIndex.search(
                    query, limit, properties.getMinScore(), strategy);
            return new KnowledgeSearchResponse(query, !matches.isEmpty(), matches);
        } catch (RuntimeException exception) {
            log.warn("SmartMall knowledge evaluation search failed; returning no evidence: {}",
                    exception.getMessage());
            log.debug("SmartMall knowledge evaluation search failure details", exception);
            return new KnowledgeSearchResponse(query, false, List.of());
        }
    }

    int indexedChunkCount() {
        return chunks.size();
    }

    private List<KnowledgeChunk> loadChunks() throws IOException {
        List<KnowledgeChunk> indexed = new ArrayList<>();
        for (KnowledgeDocument document : documentLoader.load(properties.getLocationPattern())) {
            for (KnowledgeChunkDraft draft : chunker.chunk(document)) {
                String sectionPath = String.join(" / ", draft.sectionPath());
                indexed.add(new KnowledgeChunk(
                        stableChunkId(document.documentId(), sectionPath, draft.chunkIndex()),
                        document.documentId(),
                        draft.title(),
                        draft.section(),
                        sectionPath,
                        draft.chunkIndex(),
                        document.source(),
                        document.version(),
                        document.updatedAt(),
                        draft.content(),
                        KnowledgeHashing.sha256(draft.content())));
            }
        }
        return List.copyOf(indexed);
    }

    private String stableChunkId(String documentId, String sectionPath, int chunkIndex) {
        String identity = documentId + '\n' + sectionPath + '\n' + chunkIndex;
        return UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
