package com.sep.vox.domain.service.personalization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class TopicNameMatcherTests {

    @Test
    void normalizeStripsDiacriticsPunctuationAndCase() {
        assertThat(TopicNameMatcher.normalize("  \u0110\u00e0   N\u1eb5ng, Vi\u1ec7t-Nam! ")).isEqualTo("da nang viet nam");
    }

    @Test
    void normalizeOfNullIsEmpty() {
        assertThat(TopicNameMatcher.normalize(null)).isEmpty();
    }

    @Test
    void tokenSimilarityIsJaccardOverNormalizedTokens() {
        assertThat(TopicNameMatcher.tokenSimilarity("Summer Holiday Trip", "summer trip")).isCloseTo(2.0 / 3, within(1e-9));
    }

    @Test
    void identicalNamesAreFullySimilar() {
        assertThat(TopicNameMatcher.tokenSimilarity("Food & Drink", "food drink")).isEqualTo(1.0);
    }

    @Test
    void blankNameHasNoSimilarity() {
        assertThat(TopicNameMatcher.tokenSimilarity("", "food")).isZero();
    }
}
