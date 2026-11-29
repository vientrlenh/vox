package com.sep.vox.domain.model.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AssessmentCandidateResultTests {

    private static final BigDecimal PASSING_SCORE = new BigDecimal("5.00");

    private AssessmentCandidateResult resultWith(AssessmentCandidateResultStatus status, String totalScore) {
        AssessmentCandidateResult result = new AssessmentCandidateResult();
        result.setStatus(status);
        result.setTotalScore(totalScore == null ? null : new BigDecimal(totalScore));
        return result;
    }

    @Test
    void invalidBecomesFailedWithZeroScoreWhenThereIsAPassingScore() {
        AssessmentCandidateResult result = resultWith(AssessmentCandidateResultStatus.INVALID, "9.00");

        assertThat(result.finalizeForPublish(PASSING_SCORE)).isTrue();

        assertThat(result.getStatus()).isEqualTo(AssessmentCandidateResultStatus.FAILED);
        assertThat(result.getTotalScore()).isEqualByComparingTo("0.00");
    }

    @Test
    void invalidBecomesFailedWithZeroScoreWhenThereIsNoPassingScore() {
        AssessmentCandidateResult result = resultWith(AssessmentCandidateResultStatus.INVALID, "9.00");

        assertThat(result.finalizeForPublish(null)).isTrue();

        assertThat(result.getStatus()).isEqualTo(AssessmentCandidateResultStatus.FAILED);
        assertThat(result.getTotalScore()).isEqualByComparingTo("0.00");
    }

    @ParameterizedTest
    @EnumSource(value = AssessmentCandidateResultStatus.class, names = {"RELEASED", "FINAL"})
    void scoreAtOrAbovePassingScoreBecomesPassed(AssessmentCandidateResultStatus status) {
        AssessmentCandidateResult result = resultWith(status, "5.00");

        assertThat(result.finalizeForPublish(PASSING_SCORE)).isTrue();

        assertThat(result.getStatus()).isEqualTo(AssessmentCandidateResultStatus.PASSED);
        assertThat(result.getTotalScore()).isEqualByComparingTo("5.00");
    }

    @ParameterizedTest
    @EnumSource(value = AssessmentCandidateResultStatus.class, names = {"RELEASED", "FINAL"})
    void scoreBelowPassingScoreBecomesFailed(AssessmentCandidateResultStatus status) {
        AssessmentCandidateResult result = resultWith(status, "4.99");

        assertThat(result.finalizeForPublish(PASSING_SCORE)).isTrue();

        assertThat(result.getStatus()).isEqualTo(AssessmentCandidateResultStatus.FAILED);
    }

    @Test
    void missingScoreBecomesFailedWhenThereIsAPassingScore() {
        AssessmentCandidateResult result = resultWith(AssessmentCandidateResultStatus.RELEASED, null);

        assertThat(result.finalizeForPublish(PASSING_SCORE)).isTrue();

        assertThat(result.getStatus()).isEqualTo(AssessmentCandidateResultStatus.FAILED);
    }

    @Test
    void releasedWithoutPassingScoreIsParkedAtFinal() {
        AssessmentCandidateResult result = resultWith(AssessmentCandidateResultStatus.RELEASED, "7.00");

        assertThat(result.finalizeForPublish(null)).isTrue();

        assertThat(result.getStatus()).isEqualTo(AssessmentCandidateResultStatus.FINAL);
    }

    @Test
    void finalWithoutPassingScoreStaysFinalAndReportsNoChange() {
        AssessmentCandidateResult result = resultWith(AssessmentCandidateResultStatus.FINAL, "7.00");

        assertThat(result.finalizeForPublish(null)).isFalse();

        assertThat(result.getStatus()).isEqualTo(AssessmentCandidateResultStatus.FINAL);
    }

    @ParameterizedTest
    @EnumSource(value = AssessmentCandidateResultStatus.class,
        names = {"PENDING_REVIEW", "APPEALED", "RE_GRADING", "RETAKE_REQUIRED", "PASSED", "FAILED", "DELETED"})
    void otherStatusesAreLeftUnchanged(AssessmentCandidateResultStatus status) {
        AssessmentCandidateResult result = resultWith(status, "7.00");

        assertThat(result.finalizeForPublish(PASSING_SCORE)).isFalse();

        assertThat(result.getStatus()).isEqualTo(status);
        assertThat(result.getTotalScore()).isEqualByComparingTo("7.00");
    }
}
