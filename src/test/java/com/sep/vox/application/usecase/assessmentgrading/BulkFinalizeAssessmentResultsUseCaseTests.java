package com.sep.vox.application.usecase.assessmentgrading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.sep.vox.application.port.input.command.assessmentgrading.BulkFinalizeAssessmentResultsCommand;
import com.sep.vox.application.port.input.service.AssessmentGradingAccessService;
import com.sep.vox.application.port.input.service.ResultStatusHistoryRecorder;
import com.sep.vox.application.port.input.usecase.assessmentgrading.BulkFinalizeAssessmentResultsUseCase;
import com.sep.vox.application.query.dto.BulkFinalizePreviewInfo;
import com.sep.vox.application.query.repository.AssessmentGradingQueryRepository;
import com.sep.vox.domain.model.assessment.Assessment;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResult;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResultStatus;
import com.sep.vox.domain.model.assessment.AssessmentGradingAssignment;
import com.sep.vox.domain.model.assessment.AssessmentResultStatusHistory;
import com.sep.vox.domain.model.assessment.GradingOutcome;
import com.sep.vox.domain.model.assessment.GradingRoundType;
import com.sep.vox.domain.model.assessment.ResultStatusChangeSource;
import com.sep.vox.domain.repository.AssessmentCandidateResultRepository;
import com.sep.vox.domain.repository.AssessmentGradingAssignmentRepository;
import com.sep.vox.domain.repository.AssessmentRepository;
import com.sep.vox.domain.repository.AssessmentResultStatusHistoryRepository;
import com.sep.vox.domain.message.AssessmentGradingMessages;
import com.sep.vox.support.MessageTestSupport;
import com.sep.vox.domain.message.Localizable;

/**
 * The way out of a stuck submission that blocks a whole assessment (review BE-5) -- but it only moves
 * the submission to {@code RELEASED}, NEVER produces {@code FINAL}, and must not touch a score
 * dispute that is still pending. These three points are equally important.
 */
class BulkFinalizeAssessmentResultsUseCaseTests {

    private AssessmentRepository assessmentRepository;
    private AssessmentCandidateResultRepository assessmentCandidateResultRepository;
    private AssessmentGradingAssignmentRepository assessmentGradingAssignmentRepository;
    private AssessmentGradingQueryRepository assessmentGradingQueryRepository;
    private AssessmentGradingAccessService assessmentGradingAccessService;
    private AssessmentResultStatusHistoryRepository assessmentResultStatusHistoryRepository;
    private BulkFinalizeAssessmentResultsUseCase useCase;

    private final UUID adminId = UUID.randomUUID();
    private final UUID schoolId = UUID.randomUUID();
    private final UUID assessmentId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        assessmentRepository = mock(AssessmentRepository.class);
        assessmentCandidateResultRepository = mock(AssessmentCandidateResultRepository.class);
        assessmentGradingAssignmentRepository = mock(AssessmentGradingAssignmentRepository.class);
        assessmentGradingQueryRepository = mock(AssessmentGradingQueryRepository.class);
        assessmentGradingAccessService = mock(AssessmentGradingAccessService.class);
        assessmentResultStatusHistoryRepository = mock(AssessmentResultStatusHistoryRepository.class);
        useCase = new BulkFinalizeAssessmentResultsUseCase(
            assessmentRepository, assessmentCandidateResultRepository, assessmentGradingAssignmentRepository,
            assessmentGradingQueryRepository, assessmentGradingAccessService,
            new ResultStatusHistoryRecorder(assessmentResultStatusHistoryRepository));

        Assessment assessment = new Assessment();
        assessment.setId(assessmentId);
        assessment.setSchoolId(schoolId);
        when(assessmentRepository.findById(assessmentId)).thenReturn(Optional.of(assessment));
        when(assessmentGradingAccessService.requireActiveUserId()).thenReturn(adminId);
        when(assessmentGradingAssignmentRepository.findOpenByCandidateResultIdIn(anyCollection()))
            .thenReturn(List.of());
        givenPreview(clean());
        givenResults();
    }

    private BulkFinalizePreviewInfo clean() {
        return new BulkFinalizePreviewInfo(3, 3, 0, 0, 0, 0, List.of());
    }

    private BulkFinalizePreviewInfo pendingBlocked() {
        return new BulkFinalizePreviewInfo(3, 1, 1, 1, 0, 0, List.of(UUID.randomUUID()));
    }

    private void givenPreview(BulkFinalizePreviewInfo preview) {
        when(assessmentGradingQueryRepository.previewBulkFinalize(schoolId, assessmentId)).thenReturn(preview);
    }

    private void givenResults(AssessmentCandidateResult... results) {
        when(assessmentCandidateResultRepository.findByAssessmentId(assessmentId)).thenReturn(List.of(results));
    }

    private AssessmentCandidateResult result(AssessmentCandidateResultStatus status) {
        AssessmentCandidateResult result = new AssessmentCandidateResult();
        result.setId(UUID.randomUUID());
        result.setStatus(status);
        return result;
    }

    private BulkFinalizeAssessmentResultsCommand confirmed() {
        return new BulkFinalizeAssessmentResultsCommand(assessmentId, true);
    }

    @SuppressWarnings("unchecked")
    private List<AssessmentResultStatusHistory> captureHistories() {
        ArgumentCaptor<List<AssessmentResultStatusHistory>> captor = (ArgumentCaptor<List<AssessmentResultStatusHistory>>) (ArgumentCaptor<?>)
            ArgumentCaptor.forClass(List.class);
        verify(assessmentResultStatusHistoryRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    @Test
    void should_refuse_when_papers_are_still_in_flight_and_the_admin_has_not_confirmed() {
        givenPreview(pendingBlocked());
        givenResults(result(AssessmentCandidateResultStatus.PENDING_REVIEW));

        assertThatThrownBy(() -> useCase.execute(new BulkFinalizeAssessmentResultsCommand(assessmentId, false)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.ASSESSMENT_STILL_SUBMISSIONS_NOBODY_GRADED_SUBMISSIONS.key())
            .satisfies(error -> assertThat(((Localizable) error).messageArgs()).hasSize(2));
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_SUBMISSIONS_NOBODY_GRADED_SUBMISSIONS, MessageTestSupport.ENGLISH, "1", "2")).isEqualTo("The assessment still has 1 submissions that nobody has graded and 2 submissions that are partly graded. Finish them, or confirm publishing with the current AI score.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_SUBMISSIONS_NOBODY_GRADED_SUBMISSIONS, MessageTestSupport.VIETNAMESE, "1", "2")).isEqualTo("B\u00e0i \u0111\u00e1nh gi\u00e1 v\u1eabn c\u00f2n 1 b\u00e0i n\u1ed9p ch\u01b0a ai ch\u1ea5m v\u00e0 2 b\u00e0i n\u1ed9p m\u1edbi ch\u1ea5m m\u1ed9t ph\u1ea7n. H\u00e3y ch\u1ea5m xong c\u00e1c b\u00e0i n\u00e0y, ho\u1eb7c x\u00e1c nh\u1eadn c\u00f4ng b\u1ed1 v\u1edbi \u0111i\u1ec3m AI hi\u1ec7n t\u1ea1i.");

        verify(assessmentCandidateResultRepository, never()).save(any());
    }

    @Test
    void should_refuse_while_an_appeal_is_still_open_even_when_the_admin_confirmed() {
        // The flag "publish with the AI score" is only about submissions nobody has graded. Swallowing a pending score
        // dispute too would leave the appeal stuck open forever.
        givenPreview(new BulkFinalizePreviewInfo(3, 2, 0, 0, 1, 0, List.of(UUID.randomUUID())));
        givenResults(result(AssessmentCandidateResultStatus.RELEASED));

        assertThatThrownBy(() -> useCase.execute(confirmed()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.ASSESSMENT_STILL_UNFINISHED_APPEALS_RESOLVE_REJECT.key())
            .satisfies(error -> assertThat(((Localizable) error).messageArgs()).hasSize(1));
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_UNFINISHED_APPEALS_RESOLVE_REJECT, MessageTestSupport.ENGLISH, "1")).isEqualTo("The assessment still has 1 unfinished appeals. Resolve or reject these appeals before finalizing.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_UNFINISHED_APPEALS_RESOLVE_REJECT, MessageTestSupport.VIETNAMESE, "1")).isEqualTo("B\u00e0i \u0111\u00e1nh gi\u00e1 v\u1eabn c\u00f2n 1 ph\u00fac kh\u1ea3o ch\u01b0a ho\u00e0n t\u1ea5t. H\u00e3y gi\u1ea3i quy\u1ebft ho\u1eb7c t\u1eeb ch\u1ed1i c\u00e1c ph\u00fac kh\u1ea3o n\u00e0y tr\u01b0\u1edbc khi ch\u1ed1t k\u1ebft qu\u1ea3.");

        verify(assessmentCandidateResultRepository, never()).save(any());
    }

    @Test
    void should_refuse_when_a_paper_is_still_under_appeal() {
        givenResults(
            result(AssessmentCandidateResultStatus.APPEALED),
            result(AssessmentCandidateResultStatus.PENDING_REVIEW));

        assertThatThrownBy(() -> useCase.execute(confirmed()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.ASSESSMENT_STILL_HAS_BLOCKING_SUBMISSIONS.key())
            .satisfies(error -> assertThat(((Localizable) error).messageArgs()).hasSize(1));
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_HAS_BLOCKING_SUBMISSIONS, MessageTestSupport.ENGLISH, "1")).isEqualTo("The assessment still has 1. Finalization does not decide score disputes for you: resolve these submissions first.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_HAS_BLOCKING_SUBMISSIONS, MessageTestSupport.VIETNAMESE, "1")).isEqualTo("B\u00e0i \u0111\u00e1nh gi\u00e1 v\u1eabn c\u00f2n 1. Vi\u1ec7c ch\u1ed1t k\u1ebft qu\u1ea3 kh\u00f4ng gi\u1ea3i quy\u1ebft tranh ch\u1ea5p \u0111i\u1ec3m thay b\u1ea1n: h\u00e3y x\u1eed l\u00fd c\u00e1c b\u00e0i n\u1ed9p n\u00e0y tr\u01b0\u1edbc.");

        verify(assessmentCandidateResultRepository, never()).save(any());
    }

    @Test
    void should_refuse_when_a_paper_is_being_regraded_for_an_appeal() {
        // A teacher is holding a half-graded submission in the APPEAL round -- finalizing does not decide for them.
        givenResults(result(AssessmentCandidateResultStatus.RE_GRADING));

        assertThatThrownBy(() -> useCase.execute(confirmed()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.ASSESSMENT_STILL_HAS_BLOCKING_SUBMISSIONS.key())
            .satisfies(error -> assertThat(((Localizable) error).messageArgs()).hasSize(1));
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_HAS_BLOCKING_SUBMISSIONS, MessageTestSupport.ENGLISH, "1")).isEqualTo("The assessment still has 1. Finalization does not decide score disputes for you: resolve these submissions first.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_HAS_BLOCKING_SUBMISSIONS, MessageTestSupport.VIETNAMESE, "1")).isEqualTo("B\u00e0i \u0111\u00e1nh gi\u00e1 v\u1eabn c\u00f2n 1. Vi\u1ec7c ch\u1ed1t k\u1ebft qu\u1ea3 kh\u00f4ng gi\u1ea3i quy\u1ebft tranh ch\u1ea5p \u0111i\u1ec3m thay b\u1ea1n: h\u00e3y x\u1eed l\u00fd c\u00e1c b\u00e0i n\u1ed9p n\u00e0y tr\u01b0\u1edbc.");

        verify(assessmentCandidateResultRepository, never()).save(any());
    }

    @Test
    void should_name_every_blocking_status_in_one_message() {
        // Reporting them one at a time forces the admin to click again many times before knowing what is left to handle.
        givenResults(
            result(AssessmentCandidateResultStatus.APPEALED),
            result(AssessmentCandidateResultStatus.RE_GRADING));

        assertThatThrownBy(() -> useCase.execute(confirmed()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.ASSESSMENT_STILL_HAS_BLOCKING_SUBMISSIONS.key())
            .satisfies(error -> assertThat(((Localizable) error).messageArgs()).hasSize(1));
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_HAS_BLOCKING_SUBMISSIONS, MessageTestSupport.ENGLISH, "1")).isEqualTo("The assessment still has 1. Finalization does not decide score disputes for you: resolve these submissions first.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.ASSESSMENT_STILL_HAS_BLOCKING_SUBMISSIONS, MessageTestSupport.VIETNAMESE, "1")).isEqualTo("B\u00e0i \u0111\u00e1nh gi\u00e1 v\u1eabn c\u00f2n 1. Vi\u1ec7c ch\u1ed1t k\u1ebft qu\u1ea3 kh\u00f4ng gi\u1ea3i quy\u1ebft tranh ch\u1ea5p \u0111i\u1ec3m thay b\u1ea1n: h\u00e3y x\u1eed l\u00fd c\u00e1c b\u00e0i n\u1ed9p n\u00e0y tr\u01b0\u1edbc.");
    }

    @Test
    void should_release_pending_papers_on_ai_scores_once_the_admin_confirms() {
        givenPreview(pendingBlocked());
        AssessmentCandidateResult pending = result(AssessmentCandidateResultStatus.PENDING_REVIEW);
        givenResults(pending);

        Integer changed = useCase.execute(confirmed());

        assertThat(changed).isEqualTo(1);
        assertThat(pending.getStatus()).isEqualTo(AssessmentCandidateResultStatus.RELEASED);
        assertThat(pending.getReleasedAt()).isNotNull();
        // A newly published submission is not at final review yet: publishing is where
        // PASSED/FAILED is decided.
        assertThat(pending.getFinalizedAt()).isNull();
    }

    @Test
    void should_never_produce_final() {
        // FINAL is a POST-publish status (produced by finalizeForPublish when the policy has no
        // passingScore). Producing it here would make requirePublishReadiness reject the whole
        // assessment, while the only way out of FINAL demands that the assessment has been published -- a
        // closed deadlock.
        givenPreview(pendingBlocked());
        AssessmentCandidateResult pending = result(AssessmentCandidateResultStatus.PENDING_REVIEW);
        AssessmentCandidateResult released = result(AssessmentCandidateResultStatus.RELEASED);
        givenResults(pending, released);

        useCase.execute(confirmed());

        assertThat(pending.getStatus()).isNotEqualTo(AssessmentCandidateResultStatus.FINAL);
        assertThat(released.getStatus()).isNotEqualTo(AssessmentCandidateResultStatus.FINAL);
    }

    @Test
    void should_leave_released_invalid_and_already_decided_results_alone() {
        AssessmentCandidateResult released = result(AssessmentCandidateResultStatus.RELEASED);
        AssessmentCandidateResult invalid = result(AssessmentCandidateResultStatus.INVALID);
        AssessmentCandidateResult passed = result(AssessmentCandidateResultStatus.PASSED);
        givenResults(released, invalid, passed);

        Integer changed = useCase.execute(confirmed());

        // RELEASED is ready to publish; INVALID already has its conclusion and will turn into
        // FAILED by itself (score forced to 0) when the assessment is published; PASSED is already final.
        assertThat(changed).isZero();
        assertThat(released.getStatus()).isEqualTo(AssessmentCandidateResultStatus.RELEASED);
        assertThat(invalid.getStatus()).isEqualTo(AssessmentCandidateResultStatus.INVALID);
        assertThat(passed.getStatus()).isEqualTo(AssessmentCandidateResultStatus.PASSED);
    }

    @Test
    void should_keep_the_original_released_at_when_a_paper_already_had_one() {
        // A submission that was once RELEASED and then pulled back to PENDING_REVIEW (invalidation
        // lifted) must not get its release timestamp reset: the appeal window is counted from that
        // timestamp.
        givenPreview(pendingBlocked());
        AssessmentCandidateResult pending = result(AssessmentCandidateResultStatus.PENDING_REVIEW);
        Instant originalReleasedAt = Instant.now().minus(3, ChronoUnit.DAYS);
        pending.setReleasedAt(originalReleasedAt);
        givenResults(pending);

        useCase.execute(confirmed());

        assertThat(pending.getReleasedAt()).isEqualTo(originalReleasedAt);
    }

    @Test
    void should_record_which_papers_were_published_on_ai_scores() {
        givenPreview(pendingBlocked());
        givenResults(result(AssessmentCandidateResultStatus.PENDING_REVIEW));

        useCase.execute(confirmed());

        List<AssessmentResultStatusHistory> histories = captureHistories();
        assertThat(histories).hasSize(1);
        assertThat(histories).allSatisfy(history -> {
            assertThat(history.getSource()).isEqualTo(ResultStatusChangeSource.ADMIN_BULK_FINALIZE);
            assertThat(history.getToStatus()).isEqualTo(AssessmentCandidateResultStatus.RELEASED);
            // It must be distinguishable later: this submission was published on the AI score, not
            // on a human score.
            assertThat(history.getReason()).contains("AI score");
        });
    }

    @Test
    void should_close_assignments_on_the_papers_it_released() {
        givenPreview(pendingBlocked());
        AssessmentCandidateResult pending = result(AssessmentCandidateResultStatus.PENDING_REVIEW);
        givenResults(pending);
        AssessmentGradingAssignment open = AssessmentGradingAssignment.open(pending.getId(), UUID.randomUUID(),
            GradingRoundType.INITIAL, null, null, Instant.now(), adminId, null);
        when(assessmentGradingAssignmentRepository.findOpenByCandidateResultIdIn(anyCollection()))
            .thenReturn(List.of(open));

        useCase.execute(confirmed());

        // The submission has left PENDING_REVIEW, so the INITIAL round can no longer handle it; if
        // it is not closed, the assignment hangs forever in the teacher's queue.
        assertThat(open.isCompleted()).isTrue();
        assertThat(open.getOutcome()).isEqualTo(GradingOutcome.DECLINED);
        assertThat(open.getActiveResultId()).isNull();
    }

    @Test
    void should_leave_assignments_on_papers_it_did_not_touch() {
        // A SPOT_CHECK round on a RELEASED submission and a REMEDIATION round on an INVALID submission still have
        // work to do -- closing them would erase a decision that has not been made yet.
        givenResults(
            result(AssessmentCandidateResultStatus.RELEASED),
            result(AssessmentCandidateResultStatus.INVALID));

        useCase.execute(confirmed());

        verify(assessmentGradingAssignmentRepository, never()).findOpenByCandidateResultIdIn(anyCollection());
        verify(assessmentGradingAssignmentRepository, never()).save(any());
    }
}
