package com.sep.vox.domain.service.personalization;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PracticeSessionBudgetPolicyTests {

    @Test
    void sixBandScaleGivesTheDocumentedCaps() {
        int[] caps = new int[6];
        for (int bandOrder = 1; bandOrder <= 6; bandOrder++) {
            caps[bandOrder - 1] = PracticeSessionBudgetPolicy.sessionSecondsCapForBand(bandOrder, 6);
        }

        assertThat(caps).containsExactly(720, 720, 900, 1200, 1200, 1200);
    }

    @Test
    void zeroBandCountIsTreatedAsOneBand() {
        assertThat(PracticeSessionBudgetPolicy.sessionSecondsCapForBand(1, 0)).isEqualTo(1200);
    }
}
