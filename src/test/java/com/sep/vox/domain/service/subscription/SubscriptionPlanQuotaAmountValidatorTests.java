package com.sep.vox.domain.service.subscription;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.sep.vox.domain.model.metering.QuotaType;

class SubscriptionPlanQuotaAmountValidatorTests {

    private static final QuotaType QUOTA_TYPE = QuotaType.values()[0];

    @Test
    void should_reject_a_missing_amount() {
        assertThatThrownBy(() -> SubscriptionPlanQuotaAmountValidator.requireValidIncludedAmount(QUOTA_TYPE, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("must not be blank");
    }

    @Test
    void should_reject_a_negative_amount() {
        assertThatThrownBy(() -> SubscriptionPlanQuotaAmountValidator.requireValidIncludedAmount(
            QUOTA_TYPE, new BigDecimal("-0.000001")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("must not be negative");
    }

    @Test
    void should_reject_an_amount_above_the_column_limit() {
        assertThatThrownBy(() -> SubscriptionPlanQuotaAmountValidator.requireValidIncludedAmount(
            QUOTA_TYPE, new BigDecimal("1000000000000.000000")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("exceeds the allowed limit");
    }

    @Test
    void should_accept_zero_and_the_column_limit() {
        assertThatCode(() -> {
            SubscriptionPlanQuotaAmountValidator.requireValidIncludedAmount(QUOTA_TYPE, BigDecimal.ZERO);
            SubscriptionPlanQuotaAmountValidator.requireValidIncludedAmount(
                QUOTA_TYPE, new BigDecimal("999999999999.999999"));
        }).doesNotThrowAnyException();
    }
}
