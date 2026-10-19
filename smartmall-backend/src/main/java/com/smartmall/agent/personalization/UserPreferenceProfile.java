package com.smartmall.agent.personalization;

import java.util.List;

public record UserPreferenceProfile(
        int paidOrderCount,
        List<String> categories,
        List<String> brands,
        List<String> useCases,
        List<String> preferences,
        List<Long> purchasedSkuIds) {
}
