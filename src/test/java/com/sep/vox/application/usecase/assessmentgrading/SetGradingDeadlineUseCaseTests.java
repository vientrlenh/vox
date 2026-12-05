package com.sep.vox.application.usecase.assessmentgrading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.port.input.command.assessmentgrading.SetGradingDeadlineCommand;
import com.sep.vox.application.port.input.service.AssessmentGradingAccessService;
import com.sep.vox.application.port.input.service.AssessmentGradingAccessService.GradingContext;
import com.sep.vox.application.port.input.usecase.assessmentgrading.SetGradingDeadlineUseCase;
import com.sep.vox.domain.model.assessment.AssessmentKind;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResult;
import com.sep.vox.domain.model.assessment.AssessmentGradingAssignment;
import com.sep.vox.domain.model.assessment.AssessmentSession;
import com.sep.vox.domain.model.assessment.GradingOutcome;
import com.sep.vox.domain.model.assessment.GradingRoundType;
import com.sep.vox.domain.repository.AssessmentGradingAssignmentRepository;
import com.sep.vox.domain.message.AssessmentGradingMessages;
import com.sep.vox.support.MessageTestSupport;

/**
 * Bulk deadline setting. Two easy mistakes: writing half way and only then discovering that one row is
 * invalid, and forgetting to clear the already-reminded mark so the new deadline is never reminded.
 */
class SetGradingDeadlineUseCaseTests {

    private AssessmentGradingAssignmentRepository assessmentGradingAssignmentRepository;
    private AssessmentGradingAccessService assessmentGradingAccessService;
    private SetGradingDeadlineUseCase useCase;

    private final UUID adminId = UUID.randomUUID();
    private final UUID schoolId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        assessmentGradingAssignmentRepository = mock(AssessmentGradingAssignmentRepository.class);
        assessmentGradingAccessService = mock(AssessmentGradingAccessService.class);
        useCase = new SetGradingDeadlineUseCase(
            assessmentGradingAssignmentRepository, assessmentGradingAccessService);

        when(assessmentGradingAccessService.requireActiveUserId()).thenReturn(adminId);
        when(assessmentGradingAssignmentRepository.saveAll(anyList())).thenAnswer(call -> call.getArgument(0));
    }

    private AssessmentGradingAssignment given(UUID assignmentSchoolId) {
        AssessmentGradingAssignment assignment = AssessmentGradingAssignment.open(UUID.randomUUID(), UUID.randomUUID(),
            GradingRoundType.INITIAL, null, null, Instant.now().minus(2, ChronoUnit.DAYS),
            adminId, Instant.now().minus(1, ChronoUnit.DAYS));
        assignment.setId(UUID.randomUUID());
        assignment.setRemindedAt(Instant.now().minus(6, ChronoUnit.HOURS));
        when(assessmentGradingAccessService.loadForUpdate(assignment.getId())).thenReturn(new GradingContext(
            assignment, new AssessmentCandidateResult(), new AssessmentSession(), assignmentSchoolId, "IELTS Mock", AssessmentKind.CENTRALIZED));
        return assignment;
    }

    private SetGradingDeadlineCommand command(List<UUID> ids, Instant deadline) {
        return new SetGradingDeadlineCommand(ids, deadline);
    }

    @Test
    void should_set_the_deadline_and_reset_the_reminder_mark() {
        AssessmentGradingAssignment assignment = given(schoolId);
        Instant newDeadline = Instant.now().plus(3, ChronoUnit.DAYS);

        useCase.execute(command(List.of(assignment.getId()), newDeadline));

        assertThat(assignment.getDeadlineAt()).isEqualTo(newDeadline);
        // A new deadline is a new commitment; keeping the old stamp means the teacher is never
        // reminded again.
        assertThat(assignment.getRemindedAt()).isNull();
    }

    @Test
    void should_allow_clearing_the_deadline() {
        AssessmentGradingAssignment assignment = given(schoolId);

        useCase.execute(command(List.of(assignment.getId()), null));

        assertThat(assignment.getDeadlineAt()).isNull();
        assertThat(assignment.getRemindedAt()).isNull();
    }

    @Test
    void should_reject_a_deadline_in_the_past() {
        AssessmentGradingAssignment assignment = given(schoolId);

        assertThatThrownBy(() -> useCase.execute(
            command(List.of(assignment.getId()), Instant.now().minus(1, ChronoUnit.HOURS))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.GRADING_DEADLINE_MUST_FUTURE.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.GRADING_DEADLINE_MUST_FUTURE, MessageTestSupport.ENGLISH)).isEqualTo("The grading deadline must be in the future.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.GRADING_DEADLINE_MUST_FUTURE, MessageTestSupport.VIETNAMESE)).isEqualTo("H\u1ea1n ch\u1ea5m \u0111i\u1ec3m ph\u1ea3i \u1edf trong t\u01b0\u01a1ng lai.");

        verify(assessmentGradingAssignmentRepository, never()).saveAll(anyList());
    }

    @Test
    void should_reject_an_empty_selection() {
        assertThatThrownBy(() -> useCase.execute(command(List.of(), Instant.now().plus(1, ChronoUnit.DAYS))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.AT_LEAST_ONE_ASSIGNMENT_MUST_SELECTED.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.AT_LEAST_ONE_ASSIGNMENT_MUST_SELECTED, MessageTestSupport.ENGLISH)).isEqualTo("At least one assignment must be selected to set a deadline.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.AT_LEAST_ONE_ASSIGNMENT_MUST_SELECTED, MessageTestSupport.VIETNAMESE)).isEqualTo("Ph\u1ea3i ch\u1ecdn \u00edt nh\u1ea5t m\u1ed9t ph\u00e2n c\u00f4ng \u0111\u1ec3 \u0111\u1eb7t h\u1ea1n ch\u1ea5m.");
    }

    @Test
    void should_validate_every_row_before_writing_any_of_them() {
        AssessmentGradingAssignment open = given(schoolId);
        AssessmentGradingAssignment closed = given(schoolId);
        closed.complete(GradingOutcome.UPHELD, null, Instant.now());

        assertThatThrownBy(() -> useCase.execute(
            command(List.of(open.getId(), closed.getId()), Instant.now().plus(2, ChronoUnit.DAYS))))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentGradingMessages.DEADLINE_CANNOT_SET_FINALIZED_ASSIGNMENT.key());
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.DEADLINE_CANNOT_SET_FINALIZED_ASSIGNMENT, MessageTestSupport.ENGLISH)).isEqualTo("A deadline cannot be set for a finalized assignment.");
        assertThat(MessageTestSupport.text(AssessmentGradingMessages.DEADLINE_CANNOT_SET_FINALIZED_ASSIGNMENT, MessageTestSupport.VIETNAMESE)).isEqualTo("Kh\u00f4ng th\u1ec3 \u0111\u1eb7t h\u1ea1n ch\u1ea5m cho ph\u00e2n c\u00f4ng \u0111\u00e3 ch\u1ed1t.");

        // No row is written: a partly broken batch is harder to clean up than a batch that is
        // rejected entirely.
        verify(assessmentGradingAssignmentRepository, never()).saveAll(anyList());
        assertThat(open.getRemindedAt()).isNotNull();
    }

    @Test
    void should_authorize_once_per_distinct_school() {
        AssessmentGradingAssignment first = given(schoolId);
        AssessmentGradingAssignment second = given(schoolId);

        useCase.execute(command(List.of(first.getId(), second.getId()), Instant.now().plus(2, ChronoUnit.DAYS)));

        verify(assessmentGradingAccessService, times(1)).authorizeSchoolAdmin(schoolId, adminId);
    }

    @Test
    void should_refuse_a_row_belonging_to_another_school() {
        UUID otherSchoolId = UUID.randomUUID();
        AssessmentGradingAssignment assignment = given(otherSchoolId);
        doThrow(new ForbiddenException("SECURITY")).when(assessmentGradingAccessService)
            .authorizeSchoolAdmin(any(), any());

        assertThatThrownBy(() -> useCase.execute(
            command(List.of(assignment.getId()), Instant.now().plus(2, ChronoUnit.DAYS))))
            .isInstanceOf(ForbiddenException.class);

        verify(assessmentGradingAssignmentRepository, never()).saveAll(anyList());
    }
}
