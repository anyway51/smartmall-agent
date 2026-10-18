package com.smartmall.agent.memory;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ShoppingStateExtractor {

    private static final Pattern BUDGET_PATTERN = Pattern.compile(
            "(?:预算(?:是|为)?|不超过|最多|低于|小于|under|max(?:imum)?\\s*)\\s*[￥¥]?(\\d+(?:\\.\\d{1,2})?)\\s*(?:元|块|rmb|cny)?"
                    + "|[￥¥]?(\\d+(?:\\.\\d{1,2})?)\\s*(?:元|块|rmb|cny)\\s*(?:以内|以下|之内|左右|under|or less)?",
            Pattern.CASE_INSENSITIVE);

    private static final Map<String, String> CATEGORIES = Map.ofEntries(
            Map.entry("键盘", "KEYBOARD"), Map.entry("keyboard", "KEYBOARD"),
            Map.entry("鼠标", "MOUSE"), Map.entry("mouse", "MOUSE"),
            Map.entry("耳机", "HEADPHONES"), Map.entry("headphone", "HEADPHONES"), Map.entry("headset", "HEADPHONES"),
            Map.entry("摄像头", "WEBCAM"), Map.entry("webcam", "WEBCAM"),
            Map.entry("麦克风", "MICROPHONE"), Map.entry("microphone", "MICROPHONE"),
            Map.entry("桌面配件", "DESK_ACCESSORY"),
            Map.entry("电脑配件", "COMPUTER_ACCESSORY"),
            Map.entry("手机配件", "MOBILE_ACCESSORY"));

    private static final Map<String, String> USE_CASES = Map.ofEntries(
            Map.entry("办公", "office"), Map.entry("office", "office"),
            Map.entry("游戏", "gaming"), Map.entry("gaming", "gaming"),
            Map.entry("学习", "study"), Map.entry("study", "study"),
            Map.entry("通勤", "commute"), Map.entry("commute", "commute"),
            Map.entry("旅行", "travel"), Map.entry("travel", "travel"),
            Map.entry("会议", "meeting"), Map.entry("meeting", "meeting"));

    private static final Map<String, String> PREFERENCES = Map.ofEntries(
            Map.entry("静音", "quiet"), Map.entry("安静", "quiet"), Map.entry("quiet", "quiet"), Map.entry("silent", "quiet"),
            Map.entry("无线", "wireless"), Map.entry("wireless", "wireless"),
            Map.entry("有线", "wired"), Map.entry("wired", "wired"),
            Map.entry("人体工学", "ergonomic"), Map.entry("ergonomic", "ergonomic"),
            Map.entry("机械", "mechanical"), Map.entry("mechanical", "mechanical"),
            Map.entry("轻量", "lightweight"), Map.entry("lightweight", "lightweight"),
            Map.entry("便携", "portable"), Map.entry("portable", "portable"));

    public ShoppingState merge(ShoppingState previous, String message) {
        ShoppingState base = previous == null ? ShoppingState.empty() : previous;
        String normalized = message.toLowerCase(Locale.ROOT);

        String category = findValue(normalized, CATEGORIES, base.category());
        String useCase = findValue(normalized, USE_CASES, base.useCase());
        BigDecimal budget = containsAny(normalized, "预算不限", "不限制预算", "没有预算限制", "no budget limit")
                ? null
                : extractBudget(normalized, base.maxBudget());
        LinkedHashSet<String> preferences = new LinkedHashSet<>(
                base.preferences() == null ? List.of() : base.preferences());

        if (containsAny(normalized, "不要无线", "不想要无线", "no wireless")) {
            preferences.remove("wireless");
            preferences.add("wired");
        } else if (containsAny(normalized, "不要有线", "不想要有线", "no wired")) {
            preferences.remove("wired");
            preferences.add("wireless");
        }
        removeRejectedPreference(normalized, preferences, "quiet", "不要静音", "不需要静音", "no quiet");
        removeRejectedPreference(normalized, preferences, "mechanical", "不要机械", "不需要机械", "no mechanical");
        PREFERENCES.forEach((keyword, value) -> {
            if (normalized.contains(keyword) && !isRejected(normalized, value)) {
                preferences.add(value);
            }
        });

        return new ShoppingState(
                category,
                budget,
                useCase,
                List.copyOf(preferences),
                base.candidateSkuIds() == null ? List.of() : List.copyOf(base.candidateSkuIds()));
    }

    private BigDecimal extractBudget(String message, BigDecimal fallback) {
        boolean hasBudgetLanguage = containsAny(
                message, "预算", "以内", "以下", "不超过", "最多", "低于", "小于", "元", "块", "under", "maximum", "max ");
        if (!hasBudgetLanguage) {
            return fallback;
        }
        Matcher matcher = BUDGET_PATTERN.matcher(message);
        BigDecimal candidate = null;
        while (matcher.find()) {
            String number = matcher.group(1) == null ? matcher.group(2) : matcher.group(1);
            BigDecimal value = new BigDecimal(number);
            if (value.signum() > 0) {
                candidate = value;
            }
        }
        return candidate == null ? fallback : candidate;
    }

    private String findValue(String message, Map<String, String> values, String fallback) {
        return values.entrySet().stream()
                .filter(entry -> message.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(fallback);
    }

    private boolean containsAny(String value, String... candidates) {
        for (String candidate : candidates) {
            if (value.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    private void removeRejectedPreference(
            String message,
            LinkedHashSet<String> preferences,
            String preference,
            String... rejectionPhrases) {
        if (containsAny(message, rejectionPhrases)) {
            preferences.remove(preference);
        }
    }

    private boolean isRejected(String message, String preference) {
        return switch (preference) {
            case "wireless" -> containsAny(message, "不要无线", "不想要无线", "no wireless");
            case "wired" -> containsAny(message, "不要有线", "不想要有线", "no wired");
            case "quiet" -> containsAny(message, "不要静音", "不需要静音", "no quiet");
            case "mechanical" -> containsAny(message, "不要机械", "不需要机械", "no mechanical");
            default -> false;
        };
    }
}
