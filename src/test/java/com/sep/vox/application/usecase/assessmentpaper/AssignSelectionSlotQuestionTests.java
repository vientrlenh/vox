package com.sep.vox.application.usecase.assessmentpaper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sep.vox.domain.message.AssessmentPaperMessages;
import com.sep.vox.support.MessageTestSupport;
import com.sep.vox.domain.message.Localizable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.sep.vox.application.port.input.command.assessmentpaper.UpdateAssessmentPaperItemCommand;
import com.sep.vox.application.port.input.service.AssessmentTimeQuotaGuardService;
import com.sep.vox.application.port.input.service.RecalculateAssessmentTimeDurationService;
import com.sep.vox.application.port.input.usecase.assessmentpaper.UpdateAssessmentPaperItemUseCase;
import com.sep.vox.application.port.input.service.AssessmentPaperAuthoringAccessService;
import com.sep.vox.application.port.input.service.AssessmentQuestionSecureLockService;
import com.sep.vox.application.query.repository.UserRoleQueryRepository;
import com.sep.vox.domain.model.assessment.AssessmentMember;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessment.Assessment;
import com.sep.vox.domain.model.assessment.AssessmentBlueprintSlot;
import com.sep.vox.domain.model.assessment.AssessmentBlueprintSlotType;
import com.sep.vox.domain.model.assessment.AssessmentKind;
import com.sep.vox.domain.model.assessment.AssessmentMemberRole;
import com.sep.vox.domain.model.assessment.AssessmentPaper;
import com.sep.vox.domain.model.assessment.AssessmentPaperItem;
import com.sep.vox.domain.model.assessment.AssessmentPaperStatus;
import com.sep.vox.domain.model.assessment.AssessmentSecurePoolReleaseMode;
import com.sep.vox.domain.model.assessment.AssessmentStatus;
import com.sep.vox.domain.model.question.Question;
import com.sep.vox.domain.model.question.QuestionSharing;
import com.sep.vox.domain.model.question.QuestionStatus;
import com.sep.vox.domain.model.question.QuestionType;
import com.sep.vox.domain.repository.AssessmentBlueprintSlotRepository;
import com.sep.vox.domain.repository.AssessmentMemberRepository;
import com.sep.vox.domain.repository.AssessmentPaperItemRepository;
import com.sep.vox.domain.repository.AssessmentPaperRepository;
import com.sep.vox.domain.repository.AssessmentRepository;
import com.sep.vox.domain.repository.QuestionCollaboratorRepository;
import com.sep.vox.domain.repository.QuestionAssetRepository;
import com.sep.vox.domain.repository.QuestionRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.valueobject.QuestionSelectionSpec;

/**
 * A SELECTION slot ("random pick") in the blueprint only describes criteria; the person authoring the paper picks the concrete
 * question. The old guard blocked by the whole paper ({@code kind != CLASS_TEST || blueprintId != null}) so every
 * centralized assessment could not assign a question to a SELECTION slot -- the paper was left with empty slots forever, could not be
 * SUBMITTED/LOCKED and the whole assessment flow stalled. The guard now looks per slot: only FIXED is locked.
 */
class AssignSelectionSlotQuestionTests {

    private static final UUID ASSESSMENT_ID = UUID.randomUUID();
    private static final UUID SCHOOL_ID = UUID.randomUUID();
    private static final UUID TEACHER_ID = UUID.randomUUID();
    private static final UUID PAPER_ID = UUID.randomUUID();
    private static final UUID ITEM_ID = UUID.randomUUID();
    private static final UUID SLOT_ID = UUID.randomUUID();
    private static final UUID QUESTION_ID = UUID.randomUUID();
    private static final UUID TOPIC_ID = UUID.randomUUID();

    private AssessmentRepository assessmentRepository;
    private AssessmentPaperRepository assessmentPaperRepository;
    private AssessmentPaperItemRepository assessmentPaperItemRepository;
    private AssessmentMemberRepository assessmentMemberRepository;
    private AssessmentBlueprintSlotRepository assessmentBlueprintSlotRepository;
    private QuestionRepository questionRepository;
    private AssessmentQuestionSecureLockService assessmentQuestionSecureLockService;
    private AssessmentPaper paper;
    private UpdateAssessmentPaperItemUseCase useCase;

    @BeforeEach
    void setUp() {
        assessmentRepository = mock(AssessmentRepository.class);
        assessmentPaperRepository = mock(AssessmentPaperRepository.class);
        assessmentPaperItemRepository = mock(AssessmentPaperItemRepository.class);
        assessmentMemberRepository = mock(AssessmentMemberRepository.class);
        assessmentBlueprintSlotRepository = mock(AssessmentBlueprintSlotRepository.class);
        questionRepository = mock(QuestionRepository.class);
        assessmentQuestionSecureLockService = mock(AssessmentQuestionSecureLockService.class);
        SchoolUserRepository schoolUserRepository = mock(SchoolUserRepository.class);
        UserContextPort userContextPort = mock(UserContextPort.class);

        useCase = new UpdateAssessmentPaperItemUseCase(
            assessmentRepository,
            assessmentPaperRepository,
            assessmentPaperItemRepository,
            new AssessmentPaperAuthoringAccessService(
                assessmentMemberRepository, schoolUserRepository, mock(UserRoleQueryRepository.class)),
            assessmentBlueprintSlotRepository,
            questionRepository,
            mock(QuestionAssetRepository.class),
            mock(QuestionCollaboratorRepository.class),
            schoolUserRepository,
            assessmentQuestionSecureLockService,
            mock(AssessmentTimeQuotaGuardService.class),
            mock(RecalculateAssessmentTimeDurationService.class),
            userContextPort
        );

        paper = paper(AssessmentPaperStatus.DRAFT);

        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(TEACHER_ID);
        when(assessmentPaperItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item(SLOT_ID)));
        when(assessmentPaperItemRepository.findByPaperId(PAPER_ID)).thenReturn(List.of());
        when(assessmentPaperItemRepository.save(any(AssessmentPaperItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assessmentPaperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(centralizedAssessment()));
        when(assessmentMemberRepository.findByAssessmentIdAndUserId(ASSESSMENT_ID, TEACHER_ID)).thenReturn(Optional.of(
            AssessmentMember.builder()
                    .assessmentId(ASSESSMENT_ID)
                    .userId(TEACHER_ID)
                    .role(AssessmentMemberRole.AUTHOR)
                    .grantedAt(Instant.now())
                    .grantedBy(TEACHER_ID)
                    .build()));
        when(assessmentBlueprintSlotRepository.findById(SLOT_ID))
            .thenReturn(Optional.of(slot(AssessmentBlueprintSlotType.SELECTION, null)));
        when(questionRepository.findAccessibleById(eq(QUESTION_ID), any(), any(), anyBoolean(), anyBoolean()))
            .thenReturn(Optional.of(question(QuestionStatus.PUBLISHED, QuestionType.READ_ALOUD, TOPIC_ID)));
        when(schoolUserRepository.findByUserId(TEACHER_ID)).thenReturn(Optional.empty());
    }

    /**
     * This is the main regression case of the bug: previously it always threw "tied to a blueprint,
     * cannot be edited".
     */
    @Test
    void should_assign_a_question_to_a_selection_slot_of_a_centralized_assessment() {
        useCase.execute(command());

        ArgumentCaptor<AssessmentPaperItem> captor = ArgumentCaptor.forClass(AssessmentPaperItem.class);
        verify(assessmentPaperItemRepository).save(captor.capture());
        assertThat(captor.getValue().getQuestionId()).isEqualTo(QUESTION_ID);
    }

    @Test
    void should_reject_changing_the_question_of_a_fixed_slot() {
        when(assessmentBlueprintSlotRepository.findById(SLOT_ID))
            .thenReturn(Optional.of(slot(AssessmentBlueprintSlotType.FIXED, null)));

        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentPaperMessages.QUESTION_SLOT_FIXED_BY_BLUEPRINT_ITS.key());
        assertThat(MessageTestSupport.text(AssessmentPaperMessages.QUESTION_SLOT_FIXED_BY_BLUEPRINT_ITS, MessageTestSupport.ENGLISH)).isEqualTo("This question slot is fixed by the blueprint, its question cannot be changed directly: change the blueprint version instead");
        assertThat(MessageTestSupport.text(AssessmentPaperMessages.QUESTION_SLOT_FIXED_BY_BLUEPRINT_ITS, MessageTestSupport.VIETNAMESE)).isEqualTo("V\u1ecb tr\u00ed c\u00e2u h\u1ecfi n\u00e0y do ma tr\u1eadn \u0111\u1ec1 c\u1ed1 \u0111\u1ecbnh, kh\u00f4ng th\u1ec3 \u0111\u1ed5i c\u00e2u h\u1ecfi tr\u1ef1c ti\u1ebfp: h\u00e3y \u0111\u1ed5i phi\u00ean b\u1ea3n ma tr\u1eadn \u0111\u1ec1");
    }

    @Test
    void should_assign_a_question_to_a_selection_slot_of_a_class_test_bound_to_a_blueprint() {
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(classTestAssessment(UUID.randomUUID())));

        useCase.execute(command());

        verify(assessmentPaperItemRepository).save(any(AssessmentPaperItem.class));
    }

    /**
     * When a FIXED question is archived after the blueprint is published, CreateAssessmentPaperUseCase leaves the item without a
     * slot, precisely so the CHAIR can choose another question themself -- that item must be assignable without asking the slot repo.
     */
    @Test
    void should_assign_a_question_to_an_item_without_a_blueprint_slot() {
        when(assessmentPaperItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item(null)));
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(classTestAssessment(UUID.randomUUID())));

        useCase.execute(command());

        verify(assessmentPaperItemRepository).save(any(AssessmentPaperItem.class));
        verify(assessmentBlueprintSlotRepository, never()).findById(any(UUID.class));
    }

    /** The slot was deleted while the version is still DRAFT: fail-closed would leave the paper stuck forever, so assignment is allowed. */
    @Test
    void should_assign_a_question_when_the_blueprint_slot_row_no_longer_exists() {
        when(assessmentBlueprintSlotRepository.findById(SLOT_ID)).thenReturn(Optional.empty());

        useCase.execute(command());

        verify(assessmentPaperItemRepository).save(any(AssessmentPaperItem.class));
    }

    @Test
    void should_reject_a_non_published_question_for_a_blueprint_slot() {
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(classTestAssessment(UUID.randomUUID())));
        when(questionRepository.findAccessibleById(eq(QUESTION_ID), any(), any(), anyBoolean(), anyBoolean()))
            .thenReturn(Optional.of(question(QuestionStatus.DRAFT, QuestionType.READ_ALOUD, TOPIC_ID)));

        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentPaperMessages.ONLY_PUBLISHED_QUESTION_CAN_ASSIGNED_PAPER.key());
        assertThat(MessageTestSupport.text(AssessmentPaperMessages.ONLY_PUBLISHED_QUESTION_CAN_ASSIGNED_PAPER, MessageTestSupport.ENGLISH)).isEqualTo("Only a PUBLISHED question can be assigned to a paper");
        assertThat(MessageTestSupport.text(AssessmentPaperMessages.ONLY_PUBLISHED_QUESTION_CAN_ASSIGNED_PAPER, MessageTestSupport.VIETNAMESE)).isEqualTo("Ch\u1ec9 c\u00f3 th\u1ec3 g\u00e1n c\u00e2u h\u1ecfi PUBLISHED v\u00e0o \u0111\u1ec1 thi");
    }

    @Test
    void should_reject_a_question_whose_type_does_not_match_the_slot_criteria() {
        when(assessmentBlueprintSlotRepository.findById(SLOT_ID)).thenReturn(Optional.of(
            slot(AssessmentBlueprintSlotType.SELECTION, new QuestionSelectionSpec(QuestionType.READ_ALOUD, null, null, null, null))));
        when(questionRepository.findAccessibleById(eq(QUESTION_ID), any(), any(), anyBoolean(), anyBoolean()))
            .thenReturn(Optional.of(question(QuestionStatus.PUBLISHED, QuestionType.OPINION, TOPIC_ID)));

        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentPaperMessages.QUESTION_SLOT_REQUIRES_QUESTION_TYPE_SELECTED.key())
            .satisfies(error -> assertThat(((Localizable) error).messageArgs()).containsExactly(QuestionType.READ_ALOUD));
        assertThat(MessageTestSupport.text(AssessmentPaperMessages.QUESTION_SLOT_REQUIRES_QUESTION_TYPE_SELECTED, MessageTestSupport.ENGLISH, QuestionType.READ_ALOUD)).isEqualTo("This question slot requires a question of type READ_ALOUD, the selected question does not match the criteria");
        assertThat(MessageTestSupport.text(AssessmentPaperMessages.QUESTION_SLOT_REQUIRES_QUESTION_TYPE_SELECTED, MessageTestSupport.VIETNAMESE, QuestionType.READ_ALOUD)).isEqualTo("V\u1ecb tr\u00ed c\u00e2u h\u1ecfi n\u00e0y y\u00eau c\u1ea7u c\u00e2u h\u1ecfi lo\u1ea1i READ_ALOUD, c\u00e2u h\u1ecfi \u0111\u00e3 ch\u1ecdn kh\u00f4ng kh\u1edbp ti\u00eau ch\u00ed");
    }

    @Test
    void should_reject_a_question_outside_the_topic_required_by_the_slot() {
        when(assessmentBlueprintSlotRepository.findById(SLOT_ID)).thenReturn(Optional.of(
            slot(AssessmentBlueprintSlotType.SELECTION, new QuestionSelectionSpec(null, null, null, null, TOPIC_ID))));
        when(questionRepository.findAccessibleById(eq(QUESTION_ID), any(), any(), anyBoolean(), anyBoolean()))
            .thenReturn(Optional.of(question(QuestionStatus.PUBLISHED, QuestionType.READ_ALOUD, UUID.randomUUID())));

        assertThatThrownBy(() -> useCase.execute(command()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(AssessmentPaperMessages.SELECTED_QUESTION_DOES_NOT_BELONG_TOPIC.key());
        assertThat(MessageTestSupport.text(AssessmentPaperMessages.SELECTED_QUESTION_DOES_NOT_BELONG_TOPIC, MessageTestSupport.ENGLISH)).isEqualTo("The selected question does not belong to the topic required by the question slot");
        assertThat(MessageTestSupport.text(AssessmentPaperMessages.SELECTED_QUESTION_DOES_NOT_BELONG_TOPIC, MessageTestSupport.VIETNAMESE)).isEqualTo("C\u00e2u h\u1ecfi \u0111\u00e3 ch\u1ecdn kh\u00f4ng thu\u1ed9c ch\u1ee7 \u0111\u1ec1 m\u00e0 v\u1ecb tr\u00ed c\u00e2u h\u1ecfi y\u00eau c\u1ea7u");
    }

    @Test
    void should_accept_a_question_matching_every_supported_slot_criterion() {
        when(assessmentBlueprintSlotRepository.findById(SLOT_ID)).thenReturn(Optional.of(
            slot(AssessmentBlueprintSlotType.SELECTION,
                new QuestionSelectionSpec(QuestionType.READ_ALOUD, null, null, null, TOPIC_ID))));

        useCase.execute(command());

        verify(assessmentPaperItemRepository).save(any(AssessmentPaperItem.class));
    }

    @Test
    void should_lock_the_assigned_question_into_the_assessment_secure_pool() {
        useCase.execute(command());

        verify(assessmentQuestionSecureLockService).lockQuestionForAssessment(
            eq(QUESTION_ID), eq(ASSESSMENT_ID), eq(AssessmentSecurePoolReleaseMode.MANUAL), eq(TEACHER_ID));
    }

    /** Questions of a class test unlock themselves when the test closes -- this place used to hardcode MANUAL. */
    @Test
    void should_lock_class_test_questions_with_auto_release_after_close() {
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(classTestAssessment(UUID.randomUUID())));

        useCase.execute(command());

        verify(assessmentQuestionSecureLockService).lockQuestionForAssessment(
            eq(QUESTION_ID), eq(ASSESSMENT_ID), eq(AssessmentSecurePoolReleaseMode.AUTO_AFTER_CLOSE), eq(TEACHER_ID));
    }

    @Test
    void should_send_an_approved_paper_back_to_in_review_after_assignment() {
        paper.setStatus(AssessmentPaperStatus.APPROVED);

        useCase.execute(command());

        ArgumentCaptor<AssessmentPaper> captor = ArgumentCaptor.forClass(AssessmentPaper.class);
        verify(assessmentPaperRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(AssessmentPaperStatus.IN_REVIEW);
    }

    private UpdateAssessmentPaperItemCommand command() {
        return new UpdateAssessmentPaperItemCommand(PAPER_ID, ITEM_ID, QUESTION_ID);
    }

    private AssessmentPaperItem item(UUID blueprintSlotId) {
        return AssessmentPaperItem.builder().id(ITEM_ID).blueprintSlotId(blueprintSlotId).sectionId(UUID.randomUUID())
                .paperId(PAPER_ID).order(1).weight(BigDecimal.ONE).build();
    }

    private AssessmentPaper paper(AssessmentPaperStatus status) {
        AssessmentPaper assessmentPaper = new AssessmentPaper();
        assessmentPaper.setId(PAPER_ID);
        assessmentPaper.setAssessmentId(ASSESSMENT_ID);
        assessmentPaper.setCode("EX-ABC123-P1");
        assessmentPaper.setStatus(status);
        return assessmentPaper;
    }

    private AssessmentBlueprintSlot slot(AssessmentBlueprintSlotType slotType, QuestionSelectionSpec spec) {
        AssessmentBlueprintSlot blueprintSlot = new AssessmentBlueprintSlot();
        blueprintSlot.setId(SLOT_ID);
        blueprintSlot.setSlotType(slotType);
        blueprintSlot.setSelectionSpec(spec);
        return blueprintSlot;
    }

    private Assessment centralizedAssessment() {
        Assessment assessment = new Assessment();
        assessment.setId(ASSESSMENT_ID);
        assessment.setKind(AssessmentKind.CENTRALIZED);
        assessment.setSchoolId(SCHOOL_ID);
        assessment.setCode("EX-ABC123");
        assessment.setStatus(AssessmentStatus.DRAFT);
        assessment.setBlueprintId(UUID.randomUUID());
        return assessment;
    }

    private Assessment classTestAssessment(UUID blueprintId) {
        Assessment assessment = new Assessment();
        assessment.setId(ASSESSMENT_ID);
        assessment.setKind(AssessmentKind.CLASS_TEST);
        assessment.setSchoolId(SCHOOL_ID);
        assessment.setCode("CT-ABC123");
        assessment.setStatus(AssessmentStatus.DRAFT);
        assessment.setBlueprintId(blueprintId);
        return assessment;
    }

    private Question question(QuestionStatus status, QuestionType type, UUID topicId) {
        Question question = new Question();
        question.setId(QUESTION_ID);
        question.setCode("Q-001");
        question.setCreatedBy(TEACHER_ID.toString());
        question.setSharing(QuestionSharing.SCHOOL_SHARED);
        question.setStatus(status);
        question.setType(type);
        question.setQuestionTopicId(topicId);
        question.setPreparationTimeSeconds(30);
        question.setMaxResponseSeconds(60);
        question.setCreatedAt(Instant.now());
        return question;
    }
}
