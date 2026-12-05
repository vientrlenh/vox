package com.sep.vox.application.usecase.assessmentappeal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.sep.vox.domain.message.AssessmentAppealMessages;
import com.sep.vox.support.MessageTestSupport;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.port.input.command.assessmentappeal.AssignAssessmentAppealReviewerCommand;
import com.sep.vox.application.port.input.service.AssessmentAppealAccessService;
import com.sep.vox.application.port.input.service.AssessmentAppealAccessService.AppealContext;
import com.sep.vox.application.port.input.service.ResultStatusHistoryRecorder;
import com.sep.vox.application.port.input.usecase.assessmentappeal.AssignAssessmentAppealReviewerUseCase;
import com.sep.vox.domain.repository.OutboxRepository;
import com.sep.vox.support.OutboxTestSupport;
import com.sep.vox.application.query.repository.AssessmentGradingQueryRepository;
import com.sep.vox.domain.model.assessment.AssessmentAppealStatus;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResult;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResultStatus;
import com.sep.vox.domain.model.assessment.AssessmentGradingAssignment;
import com.sep.vox.domain.model.assessment.AssessmentResultAppeal;
import com.sep.vox.domain.model.assessment.AssessmentSession;
import com.sep.vox.domain.model.assessment.GradingRoundType;
import com.sep.vox.domain.repository.AssessmentCandidateResultRepository;
import com.sep.vox.domain.repository.AssessmentGradingAssignmentRepository;
import com.sep.vox.domain.repository.AssessmentResultAppealRepository;

/**
 * The conflict-of-interest rule is the most important new business point of the appeal round:
 * the person who ruled on the score of this submission must not sit and re-examine that same ruling.
 */
class AssignAssessmentAppealReviewerUseCaseTests {

    private AssessmentResultAppealRepository assessmentResultAppealRepository;
    private AssessmentGradingAssignmentRepository assessmentGradingAssignmentRepository;
    private AssessmentCandidateResultRepository assessmentCandidateResultRepository;
    private AssessmentGradingQueryRepository assessmentGradingQueryRepository;
    private AssessmentAppealAccessService assessmentAppealAccessService;
    private OutboxRepository outboxRepository;
    private AssignAssessmentAppealReviewerUseCase useCase;

    private final UUID appealId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID schoolId = UUID.randomUUID();
    private final UUID candidateResultId = UUID.randomUUID();
    private final UUID freshTeacher = UUID.randomUUID();
    private final UUID teacherWhoGraded = UUID.randomUUID();

    private AssessmentResultAppeal appeal;
    private AssessmentCandidateResult candidateResult;

    @BeforeEach
    void setUp() {
        assessmentResultAppealRepository = mock(AssessmentResultAppealRepository.class);
        assessmentGradingAssignmentRepository = mock(AssessmentGradingAssignmentRepository.class);
        assessmentCandidateResultRepository = mock(AssessmentCandidateResultRepository.class);
        assessmentGradingQueryRepository = mock(AssessmentGradingQueryRepository.class);
        assessmentAppealAccessService = mock(AssessmentAppealAccessService.class);
        outboxRepository = mock(OutboxRepository.class);
        useCase = new AssignAssessmentAppealReviewerUseCase(
            assessmentResultAppealRepository, assessmentGradingAssignmentRepository, assessmentCandidateResultRepository,
            assessmentGradingQueryRepository, assessmentAppealAccessService,
            new ResultStatusHistoryRecorder(mock(
                com.sep.vox.domain.repository.AssessmentResultStatusHistoryRepository.class)),
            outboxRepository, OutboxTestSupport.jsonSerializationPort());

        appeal = new AssessmentResultAppeal();
        appeal.setId(appealId);
        appeal.setStatus(AssessmentAppealStatus.APPROVED);
        appeal.setDeadline(java.time.Instant.now().plus(5, ChronoUnit.DAYS));

        candidateResult = new AssessmentCandidateResult();
        candidateResult.setId(candidateResultId);
        candidateResult.setStatus(AssessmentCandidateResultStatus.APPEALED);

        when(assessmentAppealAccessService.requireActiveUserId()).thenReturn(adminId);
        when(assessmentAppealAccessService.load(appealId)).thenReturn(new AppealContext(
            appeal, candidateResult, new AssessmentSession(), schoolId, studentId, "IELTS Mock"));
        when(assessmentAppealAccessService.isTeacherOfSchool(any(), any())).thenReturn(true);
        when(assessmentGradingAssignmentRepository.findOpenByCandidateResultId(candidateResultId))
            .thenReturn(Optional.empty());
        when(assessmentGradingQueryRepository.findTeacherIdsWithHumanEvaluation(candidateResultId))
            .thenReturn(Set.of(teacherWhoGraded));
        when(assessmentGradingAssignmentRepository.save(any())).thenAnswer(invocation -> {
            AssessmentGradingAssignment saved = (AssessmentGradingAssignment) invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
    }

    private AssignAssessmentAppealReviewerCommand command(UUID reviewerId, String overrideReason) {
        return new AssignAssessmentAppealReviewerCommand(appealId, reviewerId, overrideReason, null);
    }

    private AssessmentGradingAssignment captureSaved() {
        ArgumentCaptor<AssessmentGradingAssignment> captor = ArgumentCaptor.forClass(AssessmentGradingAssignment.class);
        verify(assessmentGradingAssignmentRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void should_create_an_appeal_round_assignment() {
        useCase.execute(command(freshTeacher, null));

        AssessmentGradingAssignment assignment = captureSaved();
        assertThat(assignment.getRoundType()).isEqualTo(GradingRoundType.APPEAL);
        assertThat(assignment.getAppealId()).isEqualTo(appealId);
        assertThat(assignment.getTeacherId()).isEqualTo(freshTeacher);
        // The appeal round is a row of assignment like the other three rounds -- there is no
        // separate table anymore.
        assertThat(assignment.getActiveResultId()).isEqualTo(candidateResultId);
    }

    @Test
    void should_move_the_appeal_and_result_forward() {
        useCase.execute(command(freshTeacher, null));

        assertThat(appeal.getStatus()).isEqualTo(AssessmentAppealStatus.GRADING);
        assertThat(candidateResult.getStatus()).isEqualTo(AssessmentCandidateResultStatus.RE_GRADING);
        verify(assessmentCandidateResultRepository).save(candidateResult);
    }

    @Test
    void should_refuse_a_teacher_who_already_scored_this_paper() {
        assertThatThrownBy(() -> useCase.execute(command(teacherWhoGraded, null)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentAppealMessages.TEACHER_HAS_GRADED_SUBMISSION_BEFORE_CHOOSE.key());
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.TEACHER_HAS_GRADED_SUBMISSION_BEFORE_CHOOSE, MessageTestSupport.ENGLISH)).isEqualTo("This teacher has graded this submission before. Choose someone else, or enter a reason if you still want to assign them.");
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.TEACHER_HAS_GRADED_SUBMISSION_BEFORE_CHOOSE, MessageTestSupport.VIETNAMESE)).isEqualTo("Gi\u00e1o vi\u00ean n\u00e0y \u0111\u00e3 t\u1eebng ch\u1ea5m b\u00e0i n\u1ed9p n\u00e0y. H\u00e3y ch\u1ecdn ng\u01b0\u1eddi kh\u00e1c, ho\u1eb7c nh\u1eadp l\u00fd do n\u1ebfu b\u1ea1n v\u1eabn mu\u1ed1n ph\u00e2n c\u00f4ng h\u1ecd.");

        verify(assessmentGradingAssignmentRepository, never()).save(any());
    }

    @Test
    void should_allow_that_teacher_when_the_admin_gives_a_reason() {
        useCase.execute(command(teacherWhoGraded, "Trường chỉ có 2 giáo viên tiếng Anh"));

        // A small school with too few people is real; but the reason must stay on the appeal.
        assertThat(appeal.getReviewerOverrideReason()).isEqualTo("Trường chỉ có 2 giáo viên tiếng Anh");
        assertThat(captureSaved().getTeacherId()).isEqualTo(teacherWhoGraded);
    }

    @Test
    void should_not_record_an_override_reason_for_a_teacher_with_no_conflict() {
        useCase.execute(command(freshTeacher, "lý do thừa"));

        // A person who only UPHELD (wrote no evaluation) is not treated as conflicted, so there is
        // nothing to override and the appeal is not branded as having broken the rule.
        assertThat(appeal.getReviewerOverrideReason()).isNull();
    }

    @Test
    void should_reject_when_the_appeal_is_not_approved_yet() {
        appeal.setStatus(AssessmentAppealStatus.PENDING);

        assertThatThrownBy(() -> useCase.execute(command(freshTeacher, null)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentAppealMessages.GRADER_CAN_ONLY_ASSIGNED_APPROVED_APPEAL.key());
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.GRADER_CAN_ONLY_ASSIGNED_APPROVED_APPEAL, MessageTestSupport.ENGLISH)).isEqualTo("A grader can only be assigned to an approved appeal.");
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.GRADER_CAN_ONLY_ASSIGNED_APPROVED_APPEAL, MessageTestSupport.VIETNAMESE)).isEqualTo("Ch\u1ec9 c\u00f3 th\u1ec3 ph\u00e2n c\u00f4ng ng\u01b0\u1eddi ch\u1ea5m cho ph\u00fac kh\u1ea3o \u0111\u00e3 \u0111\u01b0\u1ee3c ph\u00ea duy\u1ec7t.");
    }

    @Test
    void should_reject_when_the_paper_is_already_being_graded_in_another_round() {
        when(assessmentGradingAssignmentRepository.findOpenByCandidateResultId(candidateResultId))
            .thenReturn(Optional.of(AssessmentGradingAssignment.open(candidateResultId, UUID.randomUUID(),
                GradingRoundType.SPOT_CHECK, null, null, java.time.Instant.now(), adminId, null)));

        // Two people scoring the same submission is the origin of review BE-4.
        assertThatThrownBy(() -> useCase.execute(command(freshTeacher, null)))
            .isInstanceOf(ResourceDuplicatedException.class);
    }

    @Test
    void should_reject_assigning_the_student_themselves() {
        assertThatThrownBy(() -> useCase.execute(command(studentId, null)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentAppealMessages.CANDIDATE_CANNOT_ASSIGNED_GRADER.key());
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.CANDIDATE_CANNOT_ASSIGNED_GRADER, MessageTestSupport.ENGLISH)).isEqualTo("The candidate cannot be assigned as the grader.");
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.CANDIDATE_CANNOT_ASSIGNED_GRADER, MessageTestSupport.VIETNAMESE)).isEqualTo("Kh\u00f4ng th\u1ec3 ph\u00e2n c\u00f4ng th\u00ed sinh l\u00e0m ng\u01b0\u1eddi ch\u1ea5m.");
    }

    @Test
    void should_reject_a_reviewer_from_another_school() {
        when(assessmentAppealAccessService.isTeacherOfSchool(freshTeacher, schoolId)).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(command(freshTeacher, null)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentAppealMessages.GRADER_MUST_TEACHER_SAME_SCHOOL_ASSESSMENT.key());
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.GRADER_MUST_TEACHER_SAME_SCHOOL_ASSESSMENT, MessageTestSupport.ENGLISH)).isEqualTo("The grader must be a teacher of the same school as the assessment.");
        assertThat(MessageTestSupport.text(AssessmentAppealMessages.GRADER_MUST_TEACHER_SAME_SCHOOL_ASSESSMENT, MessageTestSupport.VIETNAMESE)).isEqualTo("Ng\u01b0\u1eddi ch\u1ea5m ph\u1ea3i l\u00e0 gi\u00e1o vi\u00ean c\u00f9ng tr\u01b0\u1eddng v\u1edbi b\u00e0i \u0111\u00e1nh gi\u00e1.");
    }

    @Test
    void should_fall_back_to_the_appeal_deadline() {
        useCase.execute(command(freshTeacher, null));

        assertThat(captureSaved().getDeadlineAt()).isEqualTo(appeal.getDeadline());
    }
}
