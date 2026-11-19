package com.smartmall.agent.knowledge;

import org.springframework.stereotype.Component;

@Component
class ApproximateKnowledgeTokenCounter implements KnowledgeTokenCounter {

    @Override
    public int count(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }

        int tokens = 0;
        int latinRun = 0;
        for (int offset = 0; offset < text.length();) {
            int codePoint = text.codePointAt(offset);
            offset += Character.charCount(codePoint);

            if (isLatinOrDigit(codePoint)) {
                latinRun++;
                continue;
            }
            tokens += latinTokens(latinRun);
            latinRun = 0;

            if (Character.isWhitespace(codePoint)) {
                continue;
            }
            tokens++;
        }
        return tokens + latinTokens(latinRun);
    }

    private boolean isLatinOrDigit(int codePoint) {
        return codePoint < 128 && Character.isLetterOrDigit(codePoint);
    }

    private int latinTokens(int characters) {
        return characters == 0 ? 0 : Math.max(1, (characters + 3) / 4);
    }
}
