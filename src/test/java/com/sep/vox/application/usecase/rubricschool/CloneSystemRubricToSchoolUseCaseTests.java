package com.sep.vox.application.usecase.rubricschool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.rubricschool.CloneSystemRubricToSchoolCommand;
import com.sep.vox.application.port.input.command.rubricschool.CloneSystemRubricToSchoolCommand.PolicyToClone;
import com.sep.vox.application.port.input.command.assessmentpolicysystem.CreateAssessmentPolicyCommand;
import com.sep.vox.application.port.input.service.RubricCloneService;
import com.sep.vox.application.port.input.usecase.assessmentpolicyschool.CreateSchoolAssessmentPolicyUseCase;
import com.sep.vox.application.port.input.usecase.rubricschool.CloneSystemRubricToSchoolUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStatus;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStrictness;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricCriterion;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricTotalScoreMethod;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.RubricCriterionRepository;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.RubricSchoolMessages;
import com.sep.vox.support.MessageTestSupport;

/**
 * Copying a template rubric together with its template scoring policies.
 *
 * <p>Creating the policy is delegated entirely to {@code CreateSchoolAssessmentPolicyUseCase}, so the tests here
 * check exactly what this use case is responsible for: whether the command it builds copies the template's parameters
 * correctly, whether the scope follows the grade level inheritance rule, and whether a foreign template is rejected.
 */
class CloneSystemRubricToSchoolUseCaseTests {

    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID SCHOOL_ID = UUID.randomUUID();
    private static final UUID SOURCE_RUBRIC_ID = UUID.randomUUID();
    private static final UUID SOURCE_VERSION_ID = UUID.randomUUID();
    private static final UUID CLONED_VERSION_ID = UUID.randomUUID();
    private static final UUID TEMPLATE_POLICY_ID = UUID.randomUUID();
    private static final UUID LANGUAGE_ID = UUID.randomUUID();
    private static final UUID FRAMEWORK_ID = UUID.randomUUID();
    private static final UUID FRAMEWORK_VERSION_ID = UUID.randomUUID();
    private static final UUID TARGET_BAND_ID = UUID.randomUUID();

    private AssessmentPolicyRepository assessmentPolicyRepository;
    private CreateSchoolAssessmentPolicyUseCase createSchoolAssessmentPolicyUseCase;
    private AssessmentPolicy template;
    private CloneSystemRubricToSchoolUseCase useCase;

    @BeforeEach
    void setUp() {
        RubricRepository rubricRepository = mock(RubricRepository.class);
        RubricVersionRepository rubricVersionRepository = mock(RubricVersionRepository.class);
        RubricCriterionRepository rubricCriterionRepository = mock(RubricCriterionRepository.class);
        RubricCloneService rubricCloneService = mock(RubricCloneService.class);
        assessmentPolicyRepository = mock(AssessmentPolicyRepository.class);
        createSchoolAssessmentPolicyUseCase = mock(CreateSchoolAssessmentPolicyUseCase.class);
        SchoolUserRepository schoolUserRepository = mock(SchoolUserRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        UserContextPort userContextPort = mock(UserContextPort.class);

        useCase = new CloneSystemRubricToSchoolUseCase(
                rubricRepository, rubricVersionRepository, rubricCriterionRepository, rubricCloneService,
                assessmentPolicyRepository, createSchoolAssessmentPolicyUseCase,
                schoolUserRepository, userRepository, userContextPort);

        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(ADMIN_ID);
        User currentUser = mock(User.class);
        when(currentUser.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.of(currentUser));

        SchoolUser schoolUser = mock(SchoolUser.class);
        when(schoolUser.getSchoolId()).thenReturn(SCHOOL_ID);
        when(schoolUserRepository.findByUserId(ADMIN_ID)).thenReturn(Optional.of(schoolUser));

        RubricVersion sourceVersion = mock(RubricVersion.class);
        when(sourceVersion.getId()).thenReturn(SOURCE_VERSION_ID);
        when(sourceVersion.getRubricId()).thenReturn(SOURCE_RUBRIC_ID);
        when(sourceVersion.getStatus()).thenReturn(RubricStatus.PUBLISHED);
        when(sourceVersion.getTotalScoreMethod()).thenReturn(RubricTotalScoreMethod.SUM);
        when(rubricVersionRepository.findById(SOURCE_VERSION_ID)).thenReturn(Optional.of(sourceVersion));

        Rubric sourceRubric = mock(Rubric.class);
        when(sourceRubric.getOwnerType()).thenReturn(RubricOwnerType.SYSTEM);
        when(sourceRubric.getLanguageId()).thenReturn(LANGUAGE_ID);
        when(sourceRubric.getFrameworkId()).thenReturn(FRAMEWORK_ID);
        when(rubricRepository.findById(SOURCE_RUBRIC_ID)).thenReturn(Optional.of(sourceRubric));

        when(rubricCriterionRepository.findByRubricVersionId(SOURCE_VERSION_ID))
                .thenReturn(List.of(mock(RubricCriterion.class)));
        when(rubricRepository.existsByOwnerTypeAndSchoolIdAndLanguageIdAndFrameworkIdAndCode(
                any(), any(), any(), any(), any())).thenReturn(false);

        RubricVersion clonedVersion = mock(RubricVersion.class);
        when(clonedVersion.getId()).thenReturn(CLONED_VERSION_ID);
        when(rubricCloneService.cloneToSchoolAsDraft(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(clonedVersion);

        template = mock(AssessmentPolicy.class);
        when(template.getId()).thenReturn(TEMPLATE_POLICY_ID);
        when(template.getStatus()).thenReturn(AssessmentPolicyStatus.PUBLISHED);
        when(template.getLanguageId()).thenReturn(LANGUAGE_ID);
        when(template.getFrameworkVersionId()).thenReturn(FRAMEWORK_VERSION_ID);
        when(template.getTargetFrameworkBandId()).thenReturn(TARGET_BAND_ID);
        when(template.getPassingScore()).thenReturn(new BigDecimal("5.00"));
        when(template.getStrictness()).thenReturn(AssessmentPolicyStrictness.STANDARD);
        when(assessmentPolicyRepository.findPublishedSystemWideByRubricVersionId(SOURCE_VERSION_ID))
                .thenReturn(List.of(template));
    }

    private CloneSystemRubricToSchoolCommand command(List<PolicyToClone> policies) {
        return new CloneSystemRubricToSchoolCommand(
                SCHOOL_ID, SOURCE_VERSION_ID, "ENG-K10", "Bộ tiêu chí Khối 10", null, null, policies);
    }

    private PolicyToClone choice(UUID gradeLevelId, UUID schoolGradeId, UUID schoolClassId) {
        return new PolicyToClone(TEMPLATE_POLICY_ID, gradeLevelId, schoolGradeId, schoolClassId,
                Instant.parse("2026-09-01T00:00:00Z"), null);
    }

    @SuppressWarnings("unchecked")
    private List<CreateAssessmentPolicyCommand> capturePolicyCommands() {
        ArgumentCaptor<List<CreateAssessmentPolicyCommand>> captor = ArgumentCaptor.forClass(List.class);
        verify(createSchoolAssessmentPolicyUseCase).execute(captor.capture());
        return captor.getValue();
    }

    // Keeps the old behaviour: the existing "clone rubric" button still sends exactly what it did before.
    @Test
    void clonesRubricOnly_whenNoPolicyIsChosen() {
        assertThat(useCase.execute(command(List.of()))).isEqualTo(CLONED_VERSION_ID);

        verify(createSchoolAssessmentPolicyUseCase, never()).execute(any());
    }

    @Test
    void copiesTemplateParametersOntoTheClonedRubricVersion() {
        UUID classId = UUID.randomUUID();

        useCase.execute(command(List.of(choice(null, null, classId))));

        List<CreateAssessmentPolicyCommand> commands = capturePolicyCommands();
        assertThat(commands).hasSize(1);
        CreateAssessmentPolicyCommand created = commands.get(0);
        // The scoring parameters go along with the template...
        assertThat(created.frameworkVersionId()).isEqualTo(FRAMEWORK_VERSION_ID);
        assertThat(created.languageId()).isEqualTo(LANGUAGE_ID);
        assertThat(created.targetFrameworkBandId()).isEqualTo(TARGET_BAND_ID);
        assertThat(created.passingScore()).isEqualByComparingTo("5.00");
        assertThat(created.strictness()).isEqualTo(AssessmentPolicyStrictness.STANDARD);
        // ...but point to the COPY, not to the system version.
        assertThat(created.rubricVersionId()).isEqualTo(CLONED_VERSION_ID);
        assertThat(created.schoolId()).isEqualTo(SCHOOL_ID);
        assertThat(created.schoolClassId()).isEqualTo(classId);
    }

    // Why the scope must follow EACH policy: two templates with different target bands that share one Rubric
    // version can only coexist when they sit in two different scopes.
    @Test
    void carriesADistinctScopePerChosenPolicy() {
        UUID otherTemplateId = UUID.randomUUID();
        AssessmentPolicy otherTemplate = mock(AssessmentPolicy.class);
        when(otherTemplate.getId()).thenReturn(otherTemplateId);
        when(otherTemplate.getStatus()).thenReturn(AssessmentPolicyStatus.PUBLISHED);
        when(otherTemplate.getLanguageId()).thenReturn(LANGUAGE_ID);
        when(otherTemplate.getFrameworkVersionId()).thenReturn(FRAMEWORK_VERSION_ID);
        when(otherTemplate.getTargetFrameworkBandId()).thenReturn(UUID.randomUUID());
        when(otherTemplate.getStrictness()).thenReturn(AssessmentPolicyStrictness.STRICT);
        when(assessmentPolicyRepository.findPublishedSystemWideByRubricVersionId(SOURCE_VERSION_ID))
                .thenReturn(List.of(template, otherTemplate));

        UUID gradeId = UUID.randomUUID();
        UUID specialisedClassId = UUID.randomUUID();
        useCase.execute(command(List.of(
                choice(null, gradeId, null),
                new PolicyToClone(otherTemplateId, null, null, specialisedClassId,
                        Instant.parse("2026-09-01T00:00:00Z"), null))));

        List<CreateAssessmentPolicyCommand> commands = capturePolicyCommands();
        assertThat(commands).hasSize(2);
        assertThat(commands.get(0).schoolGradeId()).isEqualTo(gradeId);
        assertThat(commands.get(0).schoolClassId()).isNull();
        assertThat(commands.get(1).schoolClassId()).isEqualTo(specialisedClassId);
        assertThat(commands.get(1).schoolGradeId()).isNull();
    }

    @Test
    void inheritsTheGradeLevelWhenTheTemplatePinsOne() {
        UUID templateGradeLevelId = UUID.randomUUID();
        when(template.getGradeLevelId()).thenReturn(templateGradeLevelId);

        useCase.execute(command(List.of(choice(null, null, null))));

        assertThat(capturePolicyCommands().get(0).gradeLevelId()).isEqualTo(templateGradeLevelId);
    }

    @Test
    void rejects_whenCallerOverridesTheScopeOfATemplateThatPinsAGradeLevel() {
        when(template.getGradeLevelId()).thenReturn(UUID.randomUUID());

        assertThatThrownBy(() -> useCase.execute(command(List.of(choice(null, null, UUID.randomUUID())))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(RubricSchoolMessages.TEMPLATE_POLICY_ALREADY_TIED_SPECIFIC_GRADE.key());
        assertThat(MessageTestSupport.text(RubricSchoolMessages.TEMPLATE_POLICY_ALREADY_TIED_SPECIFIC_GRADE, MessageTestSupport.ENGLISH)).contains("keeps that grade level");
        assertThat(MessageTestSupport.text(RubricSchoolMessages.TEMPLATE_POLICY_ALREADY_TIED_SPECIFIC_GRADE, MessageTestSupport.VIETNAMESE)).isEqualTo("Ch\u00ednh s\u00e1ch m\u1eabu n\u00e0y \u0111\u00e3 g\u1eafn v\u1edbi m\u1ed9t kh\u1ed1i l\u1edbp c\u1ee5 th\u1ec3 n\u00ean b\u1ea3n sao gi\u1eef nguy\u00ean kh\u1ed1i l\u1edbp \u0111\u00f3; kh\u00f4ng ch\u1ea5p nh\u1eadn ph\u1ea1m vi kh\u00e1c.");
    }

    // A template of ANOTHER version carries parameters written for a different rubric, so attaching it to this
    // copy would grade with a scale that does not match.
    @Test
    void rejects_whenTheChosenTemplateBelongsToAnotherRubricVersion() {
        assertThatThrownBy(() -> useCase.execute(command(List.of(
                new PolicyToClone(UUID.randomUUID(), null, null, UUID.randomUUID(),
                        Instant.parse("2026-09-01T00:00:00Z"), null)))))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(createSchoolAssessmentPolicyUseCase, never()).execute(any());
    }
}
