package com.smartmall.agent.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

@Configuration
public class KnowledgeRemoteClientConfig {

    @Bean("siliconFlowEmbeddingRestClient")
    public RestClient siliconFlowEmbeddingRestClient(AgentEmbeddingProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeout());
        requestFactory.setReadTimeout(properties.getReadTimeout());
        return RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Bean("qdrantKnowledgeRestClient")
    public RestClient qdrantKnowledgeRestClient(AgentQdrantProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeout());
        requestFactory.setReadTimeout(properties.getReadTimeout());
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory);
        if (StringUtils.hasText(properties.getApiKey())) {
            builder.defaultHeader("api-key", properties.getApiKey());
        }
        return builder.build();
    }

    @Bean("siliconFlowRerankRestClient")
    public RestClient siliconFlowRerankRestClient(
            AgentRerankProperties rerankProperties,
            AgentEmbeddingProperties embeddingProperties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(rerankProperties.getConnectTimeout());
        requestFactory.setReadTimeout(rerankProperties.getReadTimeout());
        String baseUrl = StringUtils.hasText(rerankProperties.getBaseUrl())
                ? rerankProperties.getBaseUrl()
                : embeddingProperties.getBaseUrl();
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
