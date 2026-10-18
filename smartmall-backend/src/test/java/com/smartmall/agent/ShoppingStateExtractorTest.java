package com.smartmall.agent;

import com.smartmall.agent.memory.ShoppingState;
import com.smartmall.agent.memory.ShoppingStateExtractor;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ShoppingStateExtractorTest {

    private final ShoppingStateExtractor extractor = new ShoppingStateExtractor();

    @Test
    void shouldExtractExplicitShoppingConstraints() {
        ShoppingState state = extractor.merge(
                ShoppingState.empty(),
                "预算500元以内，推荐适合办公的静音无线键盘");

        assertThat(state.category()).isEqualTo("KEYBOARD");
        assertThat(state.maxBudget()).isEqualByComparingTo(new BigDecimal("500"));
        assertThat(state.useCase()).isEqualTo("office");
        assertThat(state.preferences()).contains("quiet", "wireless");
    }

    @Test
    void shouldPreservePreviousStateForNaturalFollowUp() {
        ShoppingState previous = new ShoppingState(
                "KEYBOARD",
                new BigDecimal("500"),
                "office",
                List.of("quiet"),
                List.of(2L, 6L));

        ShoppingState state = extractor.merge(previous, "便宜一点的呢？");

        assertThat(state).isEqualTo(previous);
    }

    @Test
    void shouldNotMistakeSkuNumberForBudget() {
        ShoppingState previous = new ShoppingState(
                "MOUSE", new BigDecimal("400"), "gaming", List.of(), List.of(17L));

        ShoppingState state = extractor.merge(previous, "SKU 17 缺货，有别的替代品吗？");

        assertThat(state.maxBudget()).isEqualByComparingTo("400");
    }

    @Test
    void shouldReplaceWirelessPreferenceWhenUserRejectsIt() {
        ShoppingState previous = new ShoppingState(
                "KEYBOARD", null, "office", List.of("quiet", "wireless"), List.of());

        ShoppingState state = extractor.merge(previous, "不要无线的，换成有线");

        assertThat(state.preferences()).contains("quiet", "wired").doesNotContain("wireless");
    }

    @Test
    void shouldClearConstraintsThatUserExplicitlyDrops() {
        ShoppingState previous = new ShoppingState(
                "KEYBOARD", new BigDecimal("500"), "office", List.of("quiet", "mechanical"), List.of(2L));

        ShoppingState state = extractor.merge(previous, "预算不限，也不需要机械轴");

        assertThat(state.maxBudget()).isNull();
        assertThat(state.preferences()).contains("quiet").doesNotContain("mechanical");
    }
}
