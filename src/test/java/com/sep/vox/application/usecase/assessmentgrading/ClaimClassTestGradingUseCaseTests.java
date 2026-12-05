package com.sep.vox.application.usecase.assessmentgrading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.assessmentgrading.ClaimClassTestGradingCommand;
import com.sep.vox.application.port.input.service.AssessmentGradingAccessService;
import com.sep.vox.application.port.input.usecase.assessmentgrading.ClaimClassTestGradingUseCase;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResult;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResultStatus;
import com.sep.vox.domain.model.assessment.AssessmentGradingAssignment;
import com.sep.vox.domain.model.assessment.GradingRoundType;
import com.sep.vox.domain.repository.AssessmentCandidateResultRepository;
import com.sep.vox.domain.repository.AssessmentGradingAssignmentRepository;
import com.sep.vox.domain.message.AssessmentGradingMessages;
import com.sep.vox.support.MessageTestSupport;
import com.sep.vox.domain.message.Localizable;

class ClaimClassTestGradingUseCaseTests {

    private static final UUID ASSESSMENT_ID = UUID.randomUUID();
    private static final UUID CHAIR_ID = UUID.randomUUID();
    private static final UUID RESULT_ID = UUID.randomUUID();

    private AssessmentCandidateResultRepository assessmentCandidateResultRepository;
    private AssessmentGradingAssignmentRepository assessmentGradingAssignmentRepository;
    private AssessmentGradingAccessService assessmentGradingAccessService;
    private ClaimClassTestGradingUseCase useCase;

    @BeforeEach
    void setUp() {
        assessmentCandidateResultRepository = mock(AssessmentCandidateResultRepository.class);
        assessmentGradingAssignmentRepository = mock(AssessmentGradingAssignmentRepository.class);
        assessmentGradingAccessService = mock(AssessmentGradingAccessService.class);
        useCase = new ClaimClassTestGradingUseCase(
            assessmentCandidateResultRepository, assessmentGradingAssignmentRepository, assessmentGradingAccessService);

        when(assessmentGradingAccessService.requireActiveUserId()).thenReturn(CHAIR_ID);
        when(assessmentCandidateResultRepository.findByIdIn(anyCollection()))
            .thenReturn(List.of(result(RESULT_ID, ASSESSMENT_ID, AssessmentCandidateResultStatus.RELEASED)));
        when(assessmentGradingAssignmentRepository.findOpenByCandidateResultIdIn(anyCollection())).thenReturn(List.of());
        when(assessmentGradingAssignmentRepository.saveAll(anyList())).thenAnswer(call -> {
            @SuppressWarnings("unchecked")
            List<AssessmentGradingAssignment> assignments = (List<AssessmentGradingAssignment>) call.getArgument(0);
            assignments.forEach(assignment -> assignment.setId(UUID.randomUUID()));
            return assignments;
        });
    }

    @Test
    void should_open_spot_check_assignment_for_the_chair_themselves() {
        List<UUID> ids = useCase.execute(command(GradingRoundType.SPOT_CHECK, RESULT_ID));

        assertThat(ids).hasSize(1);
        List<AssessmentGradingAssignment> captor = captureSaved();
        assertThat(captor).singleElement().satisfies(assignment -> {
            assertThat(assignment.getTeacherId()).isEqualTo(CHAIR_ID);
            assertThat(assignment.getAssignedBy()).isEqualTo(CHAIR_ID);
            assertThat(assignment.getRoundType()).isEqualTo(GradingRoundType.SPOT_CHECK);
            assertThat(assignment.getDeadlineAt()).isNull();
        });
    }

    @Test
    void should_capture_score_before_at_claim_time() {
        AssessmentCandidateResult result = result(RESULT_ID, ASSESSMENT_ID, AssessmentCandidateResultStatus.RELEASED);
        result.setTotalScore(new BigDecimal("7.50"));
        when(assessmentCandidateResultRepository.findByIdIn(anyCollection())).thenReturn(List.of(result));

        useCase.execute(command(GradingRoundType.SPOT_CHECK, RESULT_ID));

        assertThat(captureSaved()).singleElement()
            .satisfies(assignment -> assertThat(assignment.getScoreBefore()).isEqualByComparingTo("7.50"));
    }

    @Test
    void should_reject_when_caller_is_not_the_chair() {
        doThrow(new ForbiddenException("SECURITY"))
            .when(assessmentGradingAccessService).authorizeClassTestChair(eq(ASSESSMENT_ID), eq(CHAIR_ID));

        assertThatThrownBy(() -> useCase.execute(command(GradingRoundType.SPOT_CHECK, RESULT_ID)))
            .isInstanceOf(ForbiddenException.class);

        verify(assessmentGradingAssignmentRepository, never()).saveAll(anyList());
    }

    /** The appeal round is tied to one specific appeal -- it must go through the appeal screen, which knows the COI rule. */
    @Test
    void should_reject_appeal_round() {
        assertThatThrownBy(() -> useCase.execute(command(GradingRoundType.APPEAL, RESULT_ID)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.APPEAL_ROUNDS_CLAIMED_FROM_APPEAL_SCREEN.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.APPEAL_ROUNDS_CLAIMED_FROM_APPEAL_SCREEN, MessageTestSupport.ENGLISH)).isEqualTo("Appeal rounds are claimed from the appeal screen, not here.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.APPEAL_ROUNDS_CLAIMED_FROM_APPEAL_SCREEN, MessageTestSupport.VIETNAMESE)).isEqualTo("V\u00f2ng ph\u00fac kh\u1ea3o \u0111\u01b0\u1ee3c nh\u1eadn ch\u1ea5m t\u1eeb m\u00e0n h\u00ecnh ph\u00fac kh\u1ea3o, kh\u00f4ng ph\u1ea3i \u1edf \u0111\u00e2y.");

        verify(assessmentGradingAssignmentRepository, never()).saveAll(anyList());
    }

    /** The assessmentId in the URL is the thing that has passed the permission check -- an attempt of another test must be blocked. */
    @Test
    void should_reject_result_belonging_to_another_assessment() {
        when(assessmentCandidateResultRepository.findByIdIn(anyCollection())).thenReturn(List.of(
            result(RESULT_ID, UUID.randomUUID(), AssessmentCandidateResultStatus.RELEASED)));

        assertThatThrownBy(() -> useCase.execute(command(GradingRoundType.SPOT_CHECK, RESULT_ID)))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessage(AssessmentGradingMessages.SUBMISSION_DOES_NOT_BELONG_ASSESSMENT.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.SUBMISSION_DOES_NOT_BELONG_ASSESSMENT, MessageTestSupport.ENGLISH)).isEqualTo("The submission does not belong to this assessment.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.SUBMISSION_DOES_NOT_BELONG_ASSESSMENT, MessageTestSupport.VIETNAMESE)).isEqualTo("B\u00e0i n\u1ed9p kh\u00f4ng thu\u1ed9c b\u00e0i \u0111\u00e1nh gi\u00e1 n\u00e0y.");
    }

    /** SPOT_CHECK only takes RELEASED submissions -- the rule lives in GradingRoundPolicy and is not re-derived. */
    @Test
    void should_reject_result_whose_status_does_not_match_the_round() {
        when(assessmentCandidateResultRepository.findByIdIn(anyCollection())).thenReturn(List.of(
            result(RESULT_ID, ASSESSMENT_ID, AssessmentCandidateResultStatus.PENDING_REVIEW)));

        assertThatThrownBy(() -> useCase.execute(command(GradingRoundType.SPOT_CHECK, RESULT_ID)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.SUBMISSION_NOT_STATUS_SUITABLE_GRADING_ROUND.key())
            .satisfies(error -> assertThat(((Localizable) error).messageArgs()).containsExactly("SPOT_CHECK"));
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.SUBMISSION_NOT_STATUS_SUITABLE_GRADING_ROUND, MessageTestSupport.ENGLISH, "SPOT_CHECK")).isEqualTo("The submission is not in a status suitable for the grading round SPOT_CHECK.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.SUBMISSION_NOT_STATUS_SUITABLE_GRADING_ROUND, MessageTestSupport.VIETNAMESE, "SPOT_CHECK")).isEqualTo("B\u00e0i n\u1ed9p kh\u00f4ng \u1edf tr\u1ea1ng th\u00e1i ph\u00f9 h\u1ee3p cho v\u00f2ng ch\u1ea5m \u0111i\u1ec3m SPOT_CHECK.");
    }

    @Test
    void should_reject_result_that_is_already_being_graded() {
        when(assessmentGradingAssignmentRepository.findOpenByCandidateResultIdIn(anyCollection())).thenReturn(List.of(
            AssessmentGradingAssignment.open(
                RESULT_ID, CHAIR_ID, GradingRoundType.INITIAL, null, null, Instant.now(), CHAIR_ID, null)));

        assertThatThrownBy(() -> useCase.execute(command(GradingRoundType.SPOT_CHECK, RESULT_ID)))
            .isInstanceOf(ResourceDuplicatedException.class)
            .hasMessage(AssessmentGradingMessages.SUBMISSION_BEING_GRADED.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.SUBMISSION_BEING_GRADED, MessageTestSupport.ENGLISH)).isEqualTo("This submission is being graded.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.SUBMISSION_BEING_GRADED, MessageTestSupport.VIETNAMESE)).isEqualTo("B\u00e0i n\u1ed9p n\u00e0y \u0111ang \u0111\u01b0\u1ee3c ch\u1ea5m \u0111i\u1ec3m.");
    }

    @Test
    void should_reject_duplicated_results_in_one_batch() {
        assertThatThrownBy(() -> useCase.execute(
                new ClaimClassTestGradingCommand(
                    ASSESSMENT_ID, GradingRoundType.SPOT_CHECK, List.of(RESULT_ID, RESULT_ID))))
            .isInstanceOf(ResourceDuplicatedException.class);
    }

    @Test
    void should_reject_an_empty_batch() {
        assertThatThrownBy(() -> useCase.execute(
                new ClaimClassTestGradingCommand(ASSESSMENT_ID, GradingRoundType.SPOT_CHECK, List.of())))
            .isInstanceOf(IllegalArgumentException.class);

        verify(assessmentGradingAssignmentRepository, never()).saveAll(any());
    }

    private List<AssessmentGradingAssignment> captureSaved() {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AssessmentGradingAssignment>> captor = ArgumentCaptor.forClass(List.class);
        verify(assessmentGradingAssignmentRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    private ClaimClassTestGradingCommand command(GradingRoundType roundType, UUID... resultIds) {
        return new ClaimClassTestGradingCommand(ASSESSMENT_ID, roundType, List.of(resultIds));
    }

    private AssessmentCandidateResult result(UUID id, UUID assessmentId, AssessmentCandidateResultStatus status) {
        AssessmentCandidateResult result = new AssessmentCandidateResult();
        result.setId(id);
        result.setAssessmentId(assessmentId);
        result.setStatus(status);
        return result;
    }
}
