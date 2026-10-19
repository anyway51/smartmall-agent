package com.smartmall.agent.personalization;

import com.smartmall.product.recommendation.ProductRecommendationResponse;

import java.util.List;

public record PersonalizedRecommendationResult(
        UserPreferenceProfile profile,
        List<ProductRecommendationResponse> recommendations) {
}
