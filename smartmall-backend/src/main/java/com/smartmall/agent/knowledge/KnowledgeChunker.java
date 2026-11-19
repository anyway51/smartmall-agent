package com.smartmall.agent.knowledge;

import com.smartmall.agent.config.AgentKnowledgeProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

@Component
class KnowledgeChunker {

    private final AgentKnowledgeProperties properties;
    private final KnowledgeTokenCounter tokenCounter;

    KnowledgeChunker(AgentKnowledgeProperties properties, KnowledgeTokenCounter tokenCounter) {
        this.properties = properties;
        this.tokenCounter = tokenCounter;
    }

    List<KnowledgeChunkDraft> chunk(KnowledgeDocument document) {
        List<Section> sections = parseSections(document);
        List<KnowledgeChunkDraft> chunks = new ArrayList<>();
        int chunkIndex = 0;
        for (Section section : sections) {
            for (String content : splitSection(section.body())) {
                chunks.add(new KnowledgeChunkDraft(
                        section.title(),
                        section.section(),
                        section.path(),
                        chunkIndex++,
                        content));
            }
        }
        return List.copyOf(chunks);
    }

    private List<Section> parseSections(KnowledgeDocument document) {
        String title = document.source();
        List<String> headingPath = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        List<Section> sections = new ArrayList<>();

        for (String line : document.markdown().split("\n", -1)) {
            int level = headingLevel(line);
            if (level > 0) {
                flushSection(sections, title, headingPath, body);
                String heading = line.substring(level).trim();
                if (level == 1) {
                    title = heading;
                    headingPath.clear();
                } else {
                    int pathIndex = level - 2;
                    while (headingPath.size() > pathIndex) {
                        headingPath.remove(headingPath.size() - 1);
                    }
                    while (headingPath.size() < pathIndex) {
                        headingPath.add("概述");
                    }
                    headingPath.add(heading);
                }
            } else {
                body.append(line).append('\n');
            }
        }
        flushSection(sections, title, headingPath, body);
        return sections;
    }

    private int headingLevel(String line) {
        int level = 0;
        while (level < line.length() && level < 6 && line.charAt(level) == '#') {
            level++;
        }
        return level > 0 && level < line.length() && line.charAt(level) == ' ' ? level : 0;
    }

    private void flushSection(
            List<Section> sections,
            String title,
            List<String> headingPath,
            StringBuilder body) {
        String content = body.toString().trim();
        body.setLength(0);
        if (!StringUtils.hasText(content)) {
            return;
        }
        List<String> path = headingPath.isEmpty() ? List.of("概述") : List.copyOf(headingPath);
        sections.add(new Section(title, path.get(path.size() - 1), path, content));
    }

    private List<String> splitSection(String body) {
        List<String> units = new ArrayList<>();
        for (String paragraph : body.split("\\n\\s*\\n")) {
            String normalized = paragraph.strip();
            if (!normalized.isEmpty()) {
                units.addAll(splitOversizedUnit(normalized));
            }
        }

        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String unit : units) {
            String candidate = join(current.toString(), unit);
            if (current.length() > 0 && (exceedsTarget(candidate) || exceedsHardLimit(candidate))) {
                String completed = current.toString();
                chunks.add(completed);
                current.setLength(0);
                String overlap = trailingOverlap(completed);
                String withOverlap = join(overlap, unit);
                current.append(exceedsHardLimit(withOverlap) ? unit : withOverlap);
            } else {
                current.setLength(0);
                current.append(candidate);
            }
        }
        if (current.length() > 0) {
            chunks.add(current.toString());
        }
        return List.copyOf(chunks);
    }

    private List<String> splitOversizedUnit(String unit) {
        if (!exceedsHardLimit(unit)) {
            return List.of(unit);
        }

        List<String> sentences = sentences(unit);
        if (sentences.size() == 1) {
            return hardSplit(unit);
        }

        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String sentence : sentences) {
            if (exceedsHardLimit(sentence)) {
                if (current.length() > 0) {
                    result.add(current.toString());
                    current.setLength(0);
                }
                result.addAll(hardSplit(sentence));
                continue;
            }
            String candidate = join(current.toString(), sentence);
            if (current.length() > 0 && (exceedsTarget(candidate) || exceedsHardLimit(candidate))) {
                result.add(current.toString());
                current.setLength(0);
                current.append(sentence);
            } else {
                current.setLength(0);
                current.append(candidate);
            }
        }
        if (current.length() > 0) {
            result.add(current.toString());
        }
        return result;
    }

    private List<String> sentences(String text) {
        List<String> result = new ArrayList<>();
        int start = 0;
        for (int offset = 0; offset < text.length();) {
            int codePoint = text.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (isSentenceBoundary(codePoint)) {
                String sentence = text.substring(start, offset).strip();
                if (!sentence.isEmpty()) {
                    result.add(sentence);
                }
                start = offset;
            }
        }
        String tail = text.substring(start).strip();
        if (!tail.isEmpty()) {
            result.add(tail);
        }
        return result;
    }

    private boolean isSentenceBoundary(int codePoint) {
        return codePoint == '。' || codePoint == '！' || codePoint == '？' || codePoint == '；'
                || codePoint == '.' || codePoint == '!' || codePoint == '?' || codePoint == ';';
    }

    private List<String> hardSplit(String text) {
        List<String> result = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = start;
            int best = start;
            while (end < text.length()) {
                int next = end + Character.charCount(text.codePointAt(end));
                String candidate = text.substring(start, next);
                if (exceedsHardLimit(candidate)) {
                    break;
                }
                best = next;
                end = next;
            }
            if (best == start) {
                best = start + Character.charCount(text.codePointAt(start));
            }
            result.add(text.substring(start, best).strip());
            start = best;
        }
        return result;
    }

    private String trailingOverlap(String content) {
        int maximum = Math.max(0, properties.getOverlapCharacters());
        if (maximum == 0 || content.isBlank()) {
            return "";
        }
        List<String> sentences = sentences(content);
        String last = sentences.isEmpty() ? "" : sentences.get(sentences.size() - 1);
        if (last.length() <= maximum) {
            return last;
        }
        int start = last.offsetByCodePoints(last.length(), -Math.min(maximum, last.codePointCount(0, last.length())));
        return last.substring(start);
    }

    private boolean exceedsTarget(String text) {
        return text.length() > Math.max(200, properties.getTargetChunkCharacters());
    }

    private boolean exceedsHardLimit(String text) {
        return text.length() > Math.max(200, properties.getMaxChunkCharacters())
                || tokenCounter.count(text) > Math.max(100, properties.getMaxChunkTokens());
    }

    private String join(String left, String right) {
        if (!StringUtils.hasText(left)) {
            return right;
        }
        if (!StringUtils.hasText(right)) {
            return left;
        }
        return left + "\n\n" + right;
    }

    private record Section(String title, String section, List<String> path, String body) {
    }
}
