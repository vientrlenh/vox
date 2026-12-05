package com.sep.vox.application.usecase.assessmentappeal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.sep.vox.domain.message.AssessmentAppealMessages;
import com.sep.vox.support.MessageTestSupport;
import com.sep.vox.domain.message.Localizable;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.assessmentappeal.CreateAssessmentAppealCommand;
import com.sep.vox.application.port.input.service.AssessmentAppealAccessService;
import com.sep.vox.application.port.input.service.ResultStatusHistoryRecorder;
import com.sep.vox.application.port.input.service.AssessmentAppealAccessService.AppealContext;
import com.sep.vox.application.port.input.usecase.assessmentappeal.CreateAssessmentAppealUseCase;
import com.sep.vox.domain.model.assessment.AssessmentAppealStatus;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResult;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResultStatus;
import com.sep.vox.domain.model.assessment.AssessmentItemResponse;
import com.sep.vox.domain.model.assessment.AssessmentResultAppeal;
import com.sep.vox.domain.model.assessment.AssessmentResultAppealItem;
import com.sep.vox.domain.model.assessment.AssessmentSession;
import com.sep.vox.domain.repository.AssessmentCandidateResultRepository;
import com.sep.vox.domain.repository.AssessmentGradingAssignmentRepository;
import com.sep.vox.domain.repository.AssessmentItemResponseRepository;
import com.sep.vox.domain.repository.AssessmentResultAppealItemRepository;
import com.sep.vox.domain.repository.AssessmentResultAppealRepository;

public class CreateAssessmentAppealUseCaseTests {

    private AssessmentResultAppealRepository assessmentResultAppealRepository;
    private AssessmentResultAppealItemRepository assessmentResultAppealItemRepository;
    private AssessmentCandidateResultRepository assessmentCandidateResultRepository;
    private AssessmentItemResponseRepository assessmentItemResponseRepository;
    private AssessmentAppealAccessService assessmentAppealAccessService;
    private CreateAssessmentAppealUseCase useCase;

    private final UUID candidateResultId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID paperItemId = UUID.randomUUID();
    private final UUID otherPaperItemId = UUID.randomUUID();
    private final UUID responseId = UUID.randomUUID();
    private final UUID otherResponseId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID appealId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        assessmentResultAppealRepository = mock(AssessmentResultAppealRepository.class);
        assessmentResultAppealItemRepository = mock(AssessmentResultAppealItemRepository.class);
        assessmentCandidateResultRepository = mock(AssessmentCandidateResultRepository.class);
        assessmentItemResponseRepository = mock(AssessmentItemResponseRepository.class);
        assessmentAppealAccessService = mock(AssessmentAppealAccessService.class);
        useCase = new CreateAssessmentAppealUseCase(
            assessmentResultAppealRepository,
            assessmentResultAppealItemRepository,
            assessmentCandidateResultRepository,
            assessmentItemResponseRepository,
            mock(AssessmentGradingAssignmentRepository.class),
            assessmentAppealAccessService,
            mock(ResultStatusHistoryRecorder.class)
        );

        when(assessmentAppealAccessService.requireActiveUserId()).thenReturn(studentId);
        when(assessmentResultAppealRepository.save(any())).thenAnswer(invocation -> {
            AssessmentResultAppeal appeal = invocation.getArgument(0);
            appeal.setId(appealId);
            return appeal;
        });
    }

    private AppealContext context(AssessmentCandidateResultStatus status) {
        AssessmentCandidateResult candidateResult = new AssessmentCandidateResult();
        candidateResult.setId(candidateResultId);
        candidateResult.setSessionId(sessionId);
        candidateResult.setStatus(status);
        candidateResult.setTotalScore(new BigDecimal("6.00"));
        return new AppealContext(null, candidateResult, new AssessmentSession(),
            UUID.randomUUID(), studentId, "IELTS Speaking Mock");
    }

    private AssessmentItemResponse response() {
        return response(responseId, paperItemId);
    }

    private AssessmentItemResponse response(UUID id, UUID paperItem) {
        AssessmentItemResponse response = new AssessmentItemResponse();
        response.setId(id);
        response.setPaperItemId(paperItem);
        return response;
    }

    private CreateAssessmentAppealCommand command() {
        return command(List.of(paperItemId));
    }

    private CreateAssessmentAppealCommand command(List<UUID> paperItemIds) {
        return new CreateAssessmentAppealCommand(
            candidateResultId, paperItemIds, "Điểm không phản ánh đúng bài nói", null);
    }

    @SuppressWarnings("unchecked")
    private List<AssessmentResultAppealItem> captureSavedItems() {
        ArgumentCaptor<List<AssessmentResultAppealItem>> captor = ArgumentCaptor.forClass(List.class);
        verify(assessmentResultAppealItemRepository).saveAll(captor.capture());
        return captor.getValue();
    }

    @Test
    void should_create_appeal_and_resolve_response_of_the_part() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentItemResponseRepository.findBySessionId(sessionId)).thenReturn(List.of(response()));

        UUID result = useCase.execute(command());

        assertThat(result).isEqualTo(appealId);
        ArgumentCaptor<AssessmentResultAppeal> captor = ArgumentCaptor.forClass(AssessmentResultAppeal.class);
        verify(assessmentResultAppealRepository).save(captor.capture());
        AssessmentResultAppeal appeal = captor.getValue();
        assertThat(appeal.getStatus()).isEqualTo(AssessmentAppealStatus.PENDING);
        assertThat(appeal.getScoreBefore()).isEqualByComparingTo("6.00");
        assertThat(appeal.getRequestedBy()).isEqualTo(studentId);

        List<AssessmentResultAppealItem> items = captureSavedItems();
        assertThat(items).hasSize(1);
        assertThat(items.get(0).getAppealId()).isEqualTo(appealId);
        assertThat(items.get(0).getPaperItemId()).isEqualTo(paperItemId);
        assertThat(items.get(0).getResponseId()).isEqualTo(responseId);
    }

    @Test
    void should_move_candidate_result_to_appealed() {
        AssessmentAppealAccessService.AppealContext context = context(AssessmentCandidateResultStatus.RELEASED);
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId)).thenReturn(context);
        when(assessmentItemResponseRepository.findBySessionId(sessionId)).thenReturn(List.of(response()));

        useCase.execute(command());

        assertThat(context.candidateResult().getStatus()).isEqualTo(AssessmentCandidateResultStatus.APPEALED);
        verify(assessmentCandidateResultRepository).save(context.candidateResult());
    }

    @Test
    void should_reject_when_result_not_released() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.PENDING_REVIEW));

        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentAppealMessages.ONLY_PUBLISHED_RESULT_CAN_APPEALED.key());
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.ONLY_PUBLISHED_RESULT_CAN_APPEALED, MessageTestSupport.ENGLISH)).isEqualTo("Only a published result can be appealed.");
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.ONLY_PUBLISHED_RESULT_CAN_APPEALED, MessageTestSupport.VIETNAMESE)).isEqualTo("Ch\u1ec9 c\u00f3 th\u1ec3 ph\u00fac kh\u1ea3o k\u1ebft qu\u1ea3 \u0111\u00e3 \u0111\u01b0\u1ee3c c\u00f4ng b\u1ed1.");

        verify(assessmentResultAppealRepository, never()).save(any());
    }

    @Test
    void should_reject_when_an_open_appeal_already_exists() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentResultAppealRepository.existsOpenByCandidateResultId(candidateResultId)).thenReturn(true);

        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(ResourceDuplicatedException.class);

        verify(assessmentResultAppealRepository, never()).save(any());
    }

    // ---- quota of appeal rounds ------------------------------------------

    @Test
    void should_allow_a_second_appeal_after_the_first_was_published() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentResultAppealRepository.countPublishedByCandidateResultId(candidateResultId)).thenReturn(1L);
        when(assessmentItemResponseRepository.findBySessionId(sessionId)).thenReturn(List.of(response()));

        assertThat(useCase.execute(command())).isEqualTo(appealId);
    }

    @Test
    void should_reject_a_third_appeal_when_round_limit_reached() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentResultAppealRepository.countPublishedByCandidateResultId(candidateResultId)).thenReturn(2L);

        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentAppealMessages.EACH_RESULT_CAN_APPEALED_MOST_TIMES.key())
            .satisfies(error -> assertThat(((Localizable) error).messageArgs()).containsExactly(2));
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.EACH_RESULT_CAN_APPEALED_MOST_TIMES, MessageTestSupport.ENGLISH, 2)).isEqualTo("Each result can be appealed at most 2 times.");
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.EACH_RESULT_CAN_APPEALED_MOST_TIMES, MessageTestSupport.VIETNAMESE, 2)).isEqualTo("M\u1ed7i k\u1ebft qu\u1ea3 ch\u1ec9 \u0111\u01b0\u1ee3c ph\u00fac kh\u1ea3o t\u1ed1i \u0111a 2 l\u1ea7n.");

        verify(assessmentResultAppealRepository, never()).save(any());
    }

    @Test
    void should_not_count_rejected_appeals_toward_the_round_limit() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentItemResponseRepository.findBySessionId(sessionId)).thenReturn(List.of(response()));

        useCase.execute(command());

        // The quota must read the number of PUBLISHED appeals separately, not the total number of appeals of the result.
        verify(assessmentResultAppealRepository).countPublishedByCandidateResultId(candidateResultId);
        verify(assessmentResultAppealRepository, never()).findByCandidateResultId(any());
    }

    @Test
    void should_report_open_appeal_before_round_limit() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentResultAppealRepository.existsOpenByCandidateResultId(candidateResultId)).thenReturn(true);
        when(assessmentResultAppealRepository.countPublishedByCandidateResultId(candidateResultId)).thenReturn(2L);

        // When both apply, report the more specific error: an appeal is still being processed.
        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(ResourceDuplicatedException.class);
    }

    @Test
    void should_reject_when_caller_is_not_the_owning_student() {
        AssessmentAppealAccessService.AppealContext context = context(AssessmentCandidateResultStatus.RELEASED);
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId)).thenReturn(context);
        org.mockito.Mockito.doThrow(new ForbiddenException("SECURITY"))
            .when(assessmentAppealAccessService).authorizeOwningStudent(eq(context), eq(studentId));

        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(ForbiddenException.class);

        verify(assessmentResultAppealRepository, never()).save(any());
    }

    @Test
    void should_reject_when_part_has_no_response() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentItemResponseRepository.findBySessionId(sessionId)).thenReturn(List.of());

        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessageContaining("answer");
    }

    // ---- no part selected = appeal the whole submission ---------------------------

    @Test
    void should_appeal_every_answered_part_when_none_selected() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentItemResponseRepository.findBySessionId(sessionId))
            .thenReturn(List.of(response(), response(otherResponseId, otherPaperItemId)));

        assertThat(useCase.execute(command(null))).isEqualTo(appealId);

        List<AssessmentResultAppealItem> items = captureSavedItems();
        assertThat(items).extracting(item -> item.getPaperItemId())
            .containsExactly(paperItemId, otherPaperItemId);
        assertThat(items).extracting(item -> item.getResponseId())
            .containsExactly(responseId, otherResponseId);
    }

    @Test
    void should_appeal_every_answered_part_when_selection_is_empty() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentItemResponseRepository.findBySessionId(sessionId))
            .thenReturn(List.of(response(), response(otherResponseId, otherPaperItemId)));

        assertThat(useCase.execute(command(List.of()))).isEqualTo(appealId);

        assertThat(captureSavedItems()).extracting(item -> item.getPaperItemId())
            .containsExactly(paperItemId, otherPaperItemId);
    }

    @Test
    void should_reject_when_the_paper_has_no_answer_at_all() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentItemResponseRepository.findBySessionId(sessionId)).thenReturn(List.of());

        assertThatThrownBy(() -> useCase.execute(command(null)))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessage(AssessmentAppealMessages.SUBMISSION_HAS_NO_ANSWER_APPEAL.key());
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.SUBMISSION_HAS_NO_ANSWER_APPEAL, MessageTestSupport.ENGLISH)).isEqualTo("This submission has no answer to appeal.");
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.SUBMISSION_HAS_NO_ANSWER_APPEAL, MessageTestSupport.VIETNAMESE)).isEqualTo("B\u00e0i n\u1ed9p n\u00e0y kh\u00f4ng c\u00f3 c\u00e2u tr\u1ea3 l\u1eddi \u0111\u1ec3 ph\u00fac kh\u1ea3o.");

        verify(assessmentResultAppealRepository, never()).save(any());
    }

    @Test
    void should_create_appeal_with_multiple_items() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentItemResponseRepository.findBySessionId(sessionId))
            .thenReturn(List.of(response(), response(otherResponseId, otherPaperItemId)));

        UUID result = useCase.execute(command(List.of(paperItemId, otherPaperItemId)));

        assertThat(result).isEqualTo(appealId);
        List<AssessmentResultAppealItem> items = captureSavedItems();
        assertThat(items).hasSize(2);
        assertThat(items).extracting(item -> item.getPaperItemId())
            .containsExactly(paperItemId, otherPaperItemId);
        assertThat(items).extracting(item -> item.getResponseId())
            .containsExactly(responseId, otherResponseId);
    }

    @Test
    void should_reject_duplicate_paper_items() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));

        assertThatThrownBy(() -> useCase.execute(command(List.of(paperItemId, paperItemId))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentAppealMessages.SAME_ASSESSMENT_PART_MUST_NOT_SELECTED.key());
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.SAME_ASSESSMENT_PART_MUST_NOT_SELECTED, MessageTestSupport.ENGLISH)).isEqualTo("The same assessment part must not be selected twice.");
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.SAME_ASSESSMENT_PART_MUST_NOT_SELECTED, MessageTestSupport.VIETNAMESE)).isEqualTo("Kh\u00f4ng \u0111\u01b0\u1ee3c ch\u1ecdn c\u00f9ng m\u1ed9t ph\u1ea7n b\u00e0i \u0111\u00e1nh gi\u00e1 hai l\u1ea7n.");

        verify(assessmentResultAppealRepository, never()).save(any());
    }

    @Test
    void should_reject_when_any_selected_part_has_no_response() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentItemResponseRepository.findBySessionId(sessionId)).thenReturn(List.of(response()));

        assertThatThrownBy(() -> useCase.execute(command(List.of(paperItemId, otherPaperItemId))))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessageContaining("answer");

        verify(assessmentResultAppealRepository, never()).save(any());    
    }

    @Test
    void should_resolve_all_responses_with_a_single_repository_call() {
        when(assessmentAppealAccessService.loadByCandidateResultId(candidateResultId))
            .thenReturn(context(AssessmentCandidateResultStatus.RELEASED));
        when(assessmentItemResponseRepository.findBySessionId(sessionId))
            .thenReturn(List.of(response(), response(otherResponseId, otherPaperItemId)));

        useCase.execute(command(List.of(paperItemId, otherPaperItemId)));

        verify(assessmentItemResponseRepository, org.mockito.Mockito.times(1)).findBySessionId(sessionId);
    }
}
