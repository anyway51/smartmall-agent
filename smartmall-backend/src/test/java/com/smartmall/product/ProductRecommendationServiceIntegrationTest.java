package com.smartmall.product;

import com.smartmall.product.recommendation.ProductRecommendationResponse;
import com.smartmall.product.recommendation.ProductRecommendationService;
import com.smartmall.product.recommendation.RecommendationCriteria;
import com.smartmall.product.recommendation.SkuComparisonResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ProductRecommendationServiceIntegrationTest {

    @Autowired
    private ProductRecommendationService recommendationService;

    @Test
    void shouldRecommendOnlyInStockSkusMatchingBudgetUseCaseAndPreference() {
        List<ProductRecommendationResponse> results = recommendationService.recommend(
                new RecommendationCriteria("KEYBOARD", new BigDecimal("500"), "office", "quiet"),
                5);

        assertThat(results).isNotEmpty();
        assertThat(results).allSatisfy(result -> {
            assertThat(result.category()).isEqualTo("KEYBOARD");
            assertThat(result.price()).isLessThanOrEqualTo(new BigDecimal("500"));
            assertThat(result.availableQuantity()).isPositive();
            assertThat(result.reasons()).isNotEmpty();
        });
        assertThat(results.get(0).skuId()).isEqualTo(2L);
    }

    @Test
    void shouldReturnNoRecommendationWhenHardConstraintsCannotBeSatisfied() {
        List<ProductRecommendationResponse> results = recommendationService.recommend(
                new RecommendationCriteria("KEYBOARD", new BigDecimal("50"), "office", "quiet"),
                3);

        assertThat(results).isEmpty();
    }

    @Test
    void shouldCompareLiveSkuAttributesAndInventory() {
        List<SkuComparisonResponse> results = recommendationService.compareSkus(List.of(1L, 2L));

        assertThat(results).hasSize(2);
        assertThat(results).extracting(SkuComparisonResponse::switchType)
                .containsExactly("BROWN", "SILENT_RED");
        assertThat(results).extracting(SkuComparisonResponse::availableQuantity)
                .allMatch(quantity -> quantity >= 0);
    }

    @Test
    void shouldExcludeOutOfStockSkuAndFindSameCategoryAlternatives() {
        List<ProductRecommendationResponse> results = recommendationService.findAlternatives(17L, 3);

        assertThat(results).isNotEmpty();
        assertThat(results).noneMatch(result -> result.skuId() == 17L);
        assertThat(results).anyMatch(result -> result.skuId() == 16L);
        assertThat(results).allSatisfy(result -> {
            assertThat(result.category()).isEqualTo("MOUSE");
            assertThat(result.availableQuantity()).isPositive();
        });
    }
}
