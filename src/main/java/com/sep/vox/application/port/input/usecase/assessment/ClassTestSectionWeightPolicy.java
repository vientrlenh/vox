package com.sep.vox.application.port.input.usecase.assessment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import com.sep.vox.application.port.input.command.assessment.ClassTestQuestionCommand;
import com.sep.vox.application.port.input.command.assessment.ClassTestSectionCommand;
import com.sep.vox.domain.message.AssessmentMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.MessageKey;
import com.sep.vox.domain.model.assessment.AssessmentPaperSection;
import com.sep.vox.domain.message.AssessmentMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

/**
 * The weighting rule for class tests. Public because {@code CreateAssessmentPaperUseCase} (package
 * {@code usecase.assessmentpaper}) also builds class-test papers from direct questions -- two places that
 * re-derive the weighting rule will sooner or later diverge.
 */
public final class ClassTestSectionWeightPolicy {

    private static final BigDecimal WEIGHT_TOLERANCE = new BigDecimal("0.01");

    private ClassTestSectionWeightPolicy() {
    }

    public static List<BigDecimal> resolveRequestedWeights(List<ClassTestSectionCommand> sections) {
        long providedCount = sections.stream().filter(section -> section.weight() != null).count();
        if (providedCount == sections.size()) {
            List<BigDecimal> weights = sections.stream().map(command -> command.weight()).toList();
            validateWeightSum(weights, AssessmentMessages.TOTAL_SECTION_WEIGHT_MUST_1_00,
                AssessmentMessages.TOTAL_SECTION_WEIGHT_MUST_1_00_2);
            return weights;
        }
        return distributeEqualWeights(sections.size());
    }

    // H.6.4: the questions in a class test section MUST have an explicit weight (the backend does not auto-fill
    // them; the "Distribute weights automatically" button is a frontend feature, the backend only validates).
    public static List<BigDecimal> resolveQuestionWeights(List<ClassTestQuestionCommand> questions) {
        List<BigDecimal> weights = questions.stream().map(command -> command.weight()).toList();
        validateWeightSum(weights, AssessmentMessages.TOTAL_QUESTION_WEIGHT_WITHIN_SECTION_MUST,
            AssessmentMessages.TOTAL_QUESTION_WEIGHT_WITHIN_SECTION_MUST_2);
        return weights;
    }

    static void validateWeightSum(List<BigDecimal> weights, MessageKey missingWeightKey, MessageKey wrongSumKey) {
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal weight : weights) {
            if (weight == null) {
                throw new LocalizedIllegalArgumentException(missingWeightKey);
            }
            if (weight.compareTo(BigDecimal.ZERO) < 0) {
                throw new LocalizedIllegalArgumentException(AssessmentMessages.SECTION_WEIGHT_MUST_NOT_NEGATIVE);
            }
            sum = sum.add(weight);
        }
        if (sum.subtract(BigDecimal.ONE).abs().compareTo(WEIGHT_TOLERANCE) > 0) {
            throw new LocalizedIllegalArgumentException(wrongSumKey, String.valueOf(sum));
        }
    }

    static void validateStoredSectionWeights(List<AssessmentPaperSection> sections) {
        validateWeightSum(sections.stream().map(section -> section.getWeight()).toList(),
            AssessmentMessages.TOTAL_SECTION_WEIGHT_MUST_1_00, AssessmentMessages.TOTAL_SECTION_WEIGHT_MUST_1_00_2);
    }

    static boolean looksAutoWeighted(List<AssessmentPaperSection> sections) {
        if (sections.isEmpty() || sections.stream().anyMatch(section -> section.getWeight() == null)) {
            return true;
        }
        List<BigDecimal> equalWeights = distributeEqualWeights(sections.size());
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i).getWeight().subtract(equalWeights.get(i)).abs().compareTo(WEIGHT_TOLERANCE) > 0) {
                return false;
            }
        }
        return true;
    }

    static List<BigDecimal> normalizeStoredWeights(List<AssessmentPaperSection> sections) {
        BigDecimal totalWeight = sections.stream()
            .map(section -> section.getWeight() == null ? BigDecimal.ZERO : section.getWeight())
            .reduce(BigDecimal.ZERO, (a, b) -> a.add(b));
        if (totalWeight.compareTo(BigDecimal.ZERO) <= 0) {
            return distributeEqualWeights(sections.size());
        }

        List<BigDecimal> weights = new ArrayList<BigDecimal>();
        BigDecimal runningSum = BigDecimal.ZERO;
        for (int i = 0; i < sections.size() - 1; i++) {
            BigDecimal normalized = (sections.get(i).getWeight() == null ? BigDecimal.ZERO : sections.get(i).getWeight())
                .divide(totalWeight, 2, RoundingMode.HALF_UP);
            weights.add(normalized);
            runningSum = runningSum.add(normalized);
        }
        weights.add(BigDecimal.ONE.subtract(runningSum));
        return weights;
    }

    static List<BigDecimal> distributeEqualWeights(int count) {
        if (count <= 0) {
            return List.of();
        }
        List<BigDecimal> weights = new ArrayList<BigDecimal>();
        BigDecimal perItem = BigDecimal.ONE.divide(BigDecimal.valueOf(count), 2, RoundingMode.DOWN);
        BigDecimal runningSum = BigDecimal.ZERO;
        for (int i = 0; i < count - 1; i++) {
            weights.add(perItem);
            runningSum = runningSum.add(perItem);
        }
        weights.add(BigDecimal.ONE.subtract(runningSum));
        return weights;
    }
}
