package com.smartmall.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smartmall.agent.knowledge")
public class AgentKnowledgeProperties {

    private boolean enabled = true;
    private String provider = "local";
    private String locationPattern = "classpath*:knowledge/*.md";
    private int dimensions = 1024;
    private int topK = 3;
    private double minScore = 0.18;
    private int targetChunkCharacters = 600;
    private int maxChunkCharacters = 1000;
    private int overlapCharacters = 100;
    private int maxChunkTokens = 600;
    private int vectorCandidateLimit = 10;
    private int keywordCandidateLimit = 10;
    private int rrfConstant = 60;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getLocationPattern() {
        return locationPattern;
    }

    public void setLocationPattern(String locationPattern) {
        this.locationPattern = locationPattern;
    }

    public int getDimensions() {
        return dimensions;
    }

    public void setDimensions(int dimensions) {
        this.dimensions = dimensions;
    }

    public int getTopK() {
        return topK;
    }

    public void setTopK(int topK) {
        this.topK = topK;
    }

    public double getMinScore() {
        return minScore;
    }

    public void setMinScore(double minScore) {
        this.minScore = minScore;
    }

    public int getTargetChunkCharacters() {
        return targetChunkCharacters;
    }

    public void setTargetChunkCharacters(int targetChunkCharacters) {
        this.targetChunkCharacters = targetChunkCharacters;
    }

    public int getMaxChunkCharacters() {
        return maxChunkCharacters;
    }

    public void setMaxChunkCharacters(int maxChunkCharacters) {
        this.maxChunkCharacters = maxChunkCharacters;
    }

    public int getOverlapCharacters() {
        return overlapCharacters;
    }

    public void setOverlapCharacters(int overlapCharacters) {
        this.overlapCharacters = overlapCharacters;
    }

    public int getMaxChunkTokens() {
        return maxChunkTokens;
    }

    public void setMaxChunkTokens(int maxChunkTokens) {
        this.maxChunkTokens = maxChunkTokens;
    }

    public int getVectorCandidateLimit() {
        return vectorCandidateLimit;
    }

    public void setVectorCandidateLimit(int vectorCandidateLimit) {
        this.vectorCandidateLimit = vectorCandidateLimit;
    }

    public int getKeywordCandidateLimit() {
        return keywordCandidateLimit;
    }

    public void setKeywordCandidateLimit(int keywordCandidateLimit) {
        this.keywordCandidateLimit = keywordCandidateLimit;
    }

    public int getRrfConstant() {
        return rrfConstant;
    }

    public void setRrfConstant(int rrfConstant) {
        this.rrfConstant = rrfConstant;
    }
}
