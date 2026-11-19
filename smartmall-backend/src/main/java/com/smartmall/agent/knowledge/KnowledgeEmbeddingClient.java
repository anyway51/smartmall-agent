package com.smartmall.agent.knowledge;

import java.util.List;

interface KnowledgeEmbeddingClient {

    String model();

    int dimensions();

    List<float[]> embed(List<String> texts);

    default float[] embed(String text) {
        return embed(List.of(text)).get(0);
    }
}
