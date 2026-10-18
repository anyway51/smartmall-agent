package com.smartmall.product.recommendation;

import com.smartmall.common.exception.ResourceNotFoundException;
import com.smartmall.product.mapper.ProductMapper;
import com.smartmall.product.model.CatalogSku;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ProductRecommendationService {

    private static final int DEFAULT_LIMIT = 3;
    private static final int MAX_LIMIT = 5;

    private final ProductMapper productMapper;

    public ProductRecommendationService(ProductMapper productMapper) {
        this.productMapper = productMapper;
    }

    public List<ProductRecommendationResponse> recommend(RecommendationCriteria criteria, Integer requestedLimit) {
        int limit = normalizeLimit(requestedLimit);
        List<String> preferences = splitPreferences(criteria.preferences());

        List<ProductRecommendationResponse> ranked = productMapper.findRecommendationCatalog().stream()
                .filter(sku -> sku.getAvailableQuantity() != null && sku.getAvailableQuantity() > 0)
                .filter(sku -> matchesCategory(criteria.category(), sku.getCategory()))
                .filter(sku -> criteria.maxBudget() == null || sku.getPrice().compareTo(criteria.maxBudget()) <= 0)
                .filter(sku -> matchesUseCase(criteria.useCase(), sku))
                .filter(sku -> preferences.isEmpty() || preferences.stream().anyMatch(value -> searchable(sku).contains(value)))
                .map(sku -> score(sku, criteria, preferences))
                .sorted(Comparator.comparingInt(ProductRecommendationResponse::score).reversed()
                        .thenComparing(ProductRecommendationResponse::price)
                        .thenComparingLong(ProductRecommendationResponse::skuId))
                .toList();

        LinkedHashMap<Long, ProductRecommendationResponse> bestSkuByProduct = new LinkedHashMap<>();
        ranked.forEach(candidate -> bestSkuByProduct.putIfAbsent(candidate.productId(), candidate));
        return bestSkuByProduct.values().stream().limit(limit).toList();
    }

    public List<SkuComparisonResponse> compareSkus(List<Long> skuIds) {
        if (skuIds == null) {
            return List.of();
        }
        return skuIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .limit(4)
                .map(this::requireSku)
                .map(this::toComparison)
                .toList();
    }

    public List<ProductRecommendationResponse> findAlternatives(long sourceSkuId, Integer requestedLimit) {
        CatalogSku source = requireSku(sourceSkuId);
        int limit = normalizeLimit(requestedLimit);
        RecommendationCriteria criteria = new RecommendationCriteria(
                source.getCategory(),
                source.getPrice().multiply(new BigDecimal("1.25")),
                null,
                source.getConnectionType());

        return recommend(criteria, MAX_LIMIT).stream()
                .filter(candidate -> candidate.skuId() != sourceSkuId)
                .filter(candidate -> candidate.productId() != source.getProductId())
                .limit(limit)
                .map(candidate -> new ProductRecommendationResponse(
                        candidate.productId(), candidate.productName(), candidate.skuId(), candidate.skuCode(),
                        candidate.skuName(), candidate.price(), candidate.availableQuantity(), candidate.category(),
                        candidate.brand(), candidate.color(), candidate.connectionType(), candidate.switchType(),
                        candidate.noiseLevel(), candidate.score(),
                        appendReason(candidate.reasons(), "Available alternative to SKU " + sourceSkuId)))
                .toList();
    }

    private ProductRecommendationResponse score(
            CatalogSku sku,
            RecommendationCriteria criteria,
            List<String> preferences) {
        int score = 40;
        List<String> reasons = new ArrayList<>();

        if (StringUtils.hasText(criteria.category())) {
            score += 20;
            reasons.add("Matches requested category " + sku.getCategory());
        }
        if (StringUtils.hasText(criteria.useCase())) {
            score += 20;
            reasons.add("Suitable for " + criteria.useCase().trim());
        }

        String searchable = searchable(sku);
        List<String> matchedPreferences = preferences.stream().filter(searchable::contains).toList();
        score += Math.min(24, matchedPreferences.size() * 8);
        if (!matchedPreferences.isEmpty()) {
            reasons.add("Matches preferences: " + String.join(", ", matchedPreferences));
        }

        if (criteria.maxBudget() != null) {
            BigDecimal remaining = criteria.maxBudget().subtract(sku.getPrice());
            BigDecimal ratio = remaining.max(BigDecimal.ZERO)
                    .divide(criteria.maxBudget().max(BigDecimal.ONE), 2, RoundingMode.HALF_UP);
            score += Math.max(0, 10 - ratio.multiply(BigDecimal.TEN).intValue());
            reasons.add("Within budget at " + sku.getPrice());
        }

        score += Math.min(5, sku.getAvailableQuantity() / 10);
        reasons.add("In stock: " + sku.getAvailableQuantity());

        return new ProductRecommendationResponse(
                sku.getProductId(), sku.getProductName(), sku.getSkuId(), sku.getSkuCode(), sku.getSkuName(),
                sku.getPrice(), sku.getAvailableQuantity(), sku.getCategory(), sku.getBrand(), sku.getColor(),
                sku.getConnectionType(), sku.getSwitchType(), sku.getNoiseLevel(), score, List.copyOf(reasons));
    }

    private boolean matchesCategory(String requested, String actual) {
        if (!StringUtils.hasText(requested)) {
            return true;
        }
        String normalized = normalize(requested);
        normalized = switch (normalized) {
            case "键盘" -> "keyboard";
            case "鼠标" -> "mouse";
            case "耳机" -> "headphones";
            case "摄像头" -> "webcam";
            case "麦克风" -> "microphone";
            case "桌面配件" -> "desk_accessory";
            case "电脑配件" -> "computer_accessory";
            case "手机配件" -> "mobile_accessory";
            default -> normalized;
        };
        return normalize(actual).contains(normalized);
    }

    private boolean matchesUseCase(String requested, CatalogSku sku) {
        return !StringUtils.hasText(requested) || searchable(sku).contains(normalize(requested));
    }

    private String searchable(CatalogSku sku) {
        return normalize(String.join(" ", nullSafe(sku.getProductName()), nullSafe(sku.getSubtitle()),
                nullSafe(sku.getCategory()), nullSafe(sku.getBrand()), nullSafe(sku.getUseCases()),
                nullSafe(sku.getTags()), nullSafe(sku.getSkuName()), nullSafe(sku.getColor()),
                nullSafe(sku.getConnectionType()), nullSafe(sku.getSwitchType()), nullSafe(sku.getNoiseLevel())));
    }

    private List<String> splitPreferences(String preferences) {
        if (!StringUtils.hasText(preferences)) {
            return List.of();
        }
        return Arrays.stream(preferences.split("[,，;；]"))
                .map(this::normalize)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    private CatalogSku requireSku(long skuId) {
        return productMapper.findRecommendationSkuById(skuId).orElseThrow(() ->
                new ResourceNotFoundException("SKU_NOT_FOUND", "Active SKU " + skuId + " was not found"));
    }

    private SkuComparisonResponse toComparison(CatalogSku sku) {
        return new SkuComparisonResponse(
                sku.getProductId(), sku.getProductName(), sku.getSkuId(), sku.getSkuCode(), sku.getSkuName(),
                sku.getPrice(), sku.getAvailableQuantity() == null ? 0 : sku.getAvailableQuantity(),
                sku.getCategory(), sku.getBrand(), sku.getUseCases(), sku.getTags(), sku.getColor(),
                sku.getConnectionType(), sku.getSwitchType(), sku.getNoiseLevel());
    }

    private int normalizeLimit(Integer requestedLimit) {
        return requestedLimit == null ? DEFAULT_LIMIT : Math.max(1, Math.min(MAX_LIMIT, requestedLimit));
    }

    private String normalize(String value) {
        return nullSafe(value).trim().toLowerCase(Locale.ROOT);
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private List<String> appendReason(List<String> reasons, String reason) {
        List<String> copy = new ArrayList<>(reasons);
        copy.add(reason);
        return List.copyOf(copy);
    }
}
