package com.smartmall.agent.knowledge;

import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
class KnowledgeDocumentLoader {

    private final PathMatchingResourcePatternResolver resourceResolver;

    KnowledgeDocumentLoader(ResourceLoader resourceLoader) {
        this.resourceResolver = new PathMatchingResourcePatternResolver(resourceLoader);
    }

    List<KnowledgeDocument> load(String locationPattern) throws IOException {
        Resource[] resources = resourceResolver.getResources(locationPattern);
        List<KnowledgeDocument> documents = new ArrayList<>(resources.length);
        for (Resource resource : resources) {
            String source = resource.getFilename() == null ? resource.getDescription() : resource.getFilename();
            String raw = resource.getContentAsString(StandardCharsets.UTF_8).replace("\r\n", "\n");
            documents.add(parse(source, raw));
        }
        return List.copyOf(documents);
    }

    KnowledgeDocument parse(String source, String raw) {
        Map<String, String> metadata = new LinkedHashMap<>();
        String markdown = raw;
        if (raw.startsWith("---\n")) {
            int closing = raw.indexOf("\n---\n", 4);
            if (closing >= 0) {
                String header = raw.substring(4, closing);
                for (String line : header.split("\n")) {
                    int separator = line.indexOf(':');
                    if (separator > 0) {
                        metadata.put(line.substring(0, separator).trim(), line.substring(separator + 1).trim());
                    }
                }
                markdown = raw.substring(closing + 5).stripLeading();
            }
        }

        String fallbackId = source.replaceFirst("(?i)\\.md$", "");
        return new KnowledgeDocument(
                valueOrDefault(metadata.get("documentId"), fallbackId),
                source,
                valueOrDefault(metadata.get("version"), "unversioned"),
                valueOrDefault(metadata.get("updatedAt"), ""),
                markdown);
    }

    private String valueOrDefault(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }
}
