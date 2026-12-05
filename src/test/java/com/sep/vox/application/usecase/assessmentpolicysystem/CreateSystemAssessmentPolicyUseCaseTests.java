package com.sep.vox.application.usecase.assessmentpolicysystem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.sep.vox.domain.message.AssessmentPolicySystemMessages;
import com.sep.vox.support.MessageTestSupport;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.port.input.command.assessmentpolicysystem.CreateAssessmentPolicyCommand;
import com.sep.vox.application.port.input.usecase.assessmentpolicysystem.CreateSystemAssessmentPolicyUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.framework.FrameworkResultBand;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.repository.GradeLevelRepository;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.SupportedLanguageRepository;
import com.sep.vox.domain.repository.UserRepository;

/**
 * 1 Rubric Version may be attached to many Assessment Policies with different scopes (language/framework).
 */
class CreateSystemAssessmentPolicyUseCaseTests {

    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID FRAMEWORK_ID = UUID.randomUUID();
    private static final UUID FRAMEWORK_VERSION_ID = UUID.randomUUID();
    private static final UUID RUBRIC_ID = UUID.randomUUID();
    private static final UUID RUBRIC_VERSION_ID = UUID.randomUUID();
    private static final UUID TARGET_BAND_ID = UUID.randomUUID();

    private AssessmentPolicyRepository assessmentPolicyRepository;
    private RubricVersionRepository rubricVersionRepository;
    private RubricRepository rubricRepository;
    private CreateSystemAssessmentPolicyUseCase useCase;

    @BeforeEach
    void setUp() {
        assessmentPolicyRepository = mock(AssessmentPolicyRepository.class);
        FrameworkVersionRepository frameworkVersionRepository = mock(FrameworkVersionRepository.class);
        FrameworkResultBandRepository frameworkResultBandRepository = mock(FrameworkResultBandRepository.class);
        rubricVersionRepository = mock(RubricVersionRepository.class);
        rubricRepository = mock(RubricRepository.class);
        SupportedLanguageRepository languageRepository = mock(SupportedLanguageRepository.class);
        GradeLevelRepository gradeLevelRepository = mock(GradeLevelRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        UserContextPort userContextPort = mock(UserContextPort.class);

        useCase = new CreateSystemAssessmentPolicyUseCase(
                assessmentPolicyRepository, frameworkVersionRepository, frameworkResultBandRepository,
                rubricVersionRepository, rubricRepository, languageRepository, gradeLevelRepository,
                userRepository, userContextPort);

        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(ADMIN_ID);
        User currentUser = mock(User.class);
        when(currentUser.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.of(currentUser));

        FrameworkVersion frameworkVersion = mock(FrameworkVersion.class);
        when(frameworkVersion.getStatus()).thenReturn(FrameworkVersionStatus.PUBLISHED);
        when(frameworkVersion.getFrameworkId()).thenReturn(FRAMEWORK_ID);
        when(frameworkVersionRepository.findById(FRAMEWORK_VERSION_ID)).thenReturn(Optional.of(frameworkVersion));

        when(languageRepository.existsById(any())).thenReturn(true);

        FrameworkResultBand targetBand = mock(FrameworkResultBand.class);
        when(targetBand.getFrameworkVersionId()).thenReturn(FRAMEWORK_VERSION_ID);
        when(frameworkResultBandRepository.findById(TARGET_BAND_ID)).thenReturn(Optional.of(targetBand));

        RubricVersion rubricVersion = mock(RubricVersion.class);
        when(rubricVersion.getStatus()).thenReturn(RubricStatus.DRAFT);
        when(rubricVersion.getRubricId()).thenReturn(RUBRIC_ID);
        when(rubricVersionRepository.findById(RUBRIC_VERSION_ID)).thenReturn(Optional.of(rubricVersion));

        Rubric rubric = mock(Rubric.class);
        when(rubric.getOwnerType()).thenReturn(RubricOwnerType.SYSTEM);
        when(rubric.getFrameworkId()).thenReturn(FRAMEWORK_ID);
        when(rubricRepository.findById(RUBRIC_ID)).thenReturn(Optional.of(rubric));

        when(assessmentPolicyRepository.existsActiveForScopeAnyRubricVersion(any(), any(), any(), any(), any(), any()))
                .thenReturn(false);
        when(assessmentPolicyRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateAssessmentPolicyCommand command(UUID languageId) {
        return new CreateAssessmentPolicyCommand(
                null, FRAMEWORK_VERSION_ID, RUBRIC_VERSION_ID, languageId,
                null, null, null, TARGET_BAND_ID, null, null,
                Instant.now(), null);
    }

    @Test
    void succeeds_whenRubricVersionNotYetUsed() {
        when(assessmentPolicyRepository.findMaxVersionForScope(any(), any(), any(), any(), any(), any())).thenReturn(0);

        List<UUID> ids = useCase.execute(List.of(command(UUID.randomUUID())));

        org.assertj.core.api.Assertions.assertThat(ids).hasSize(1);
    }

    @Test
    void allows_whenSameBatchReusesRubricVersionAcrossDifferentScopes() {
        when(assessmentPolicyRepository.findMaxVersionForScope(any(), any(), any(), any(), any(), any())).thenReturn(0);

        List<CreateAssessmentPolicyCommand> commands = List.of(
                command(UUID.randomUUID()),
                command(UUID.randomUUID()) // another language -> another scope, same rubricVersionId
        );

        org.assertj.core.api.Assertions.assertThat(useCase.execute(commands)).hasSize(2);
    }

    @Test
    void stillRejects_whenTwoPoliciesInBatchShareTheSameScope() {
        when(assessmentPolicyRepository.findMaxVersionForScope(any(), any(), any(), any(), any(), any())).thenReturn(0);
        UUID languageId = UUID.randomUUID();

        assertThatThrownBy(() -> useCase.execute(List.of(command(languageId), command(languageId))))
                .isInstanceOf(ResourceDuplicatedException.class)
                .hasMessage(AssessmentPolicySystemMessages.SAME_CREATION_REQUEST_CONTAINS_TWO_ASSESSMENT.key());
        assertThat(MessageTestSupport.text(AssessmentPolicySystemMessages.SAME_CREATION_REQUEST_CONTAINS_TWO_ASSESSMENT, MessageTestSupport.ENGLISH)).isEqualTo("The same creation request contains two Assessment Policies with the same language and framework. Each scope may have only one policy.");
        assertThat(MessageTestSupport.text(AssessmentPolicySystemMessages.SAME_CREATION_REQUEST_CONTAINS_TWO_ASSESSMENT, MessageTestSupport.VIETNAMESE)).isEqualTo("Y\u00eau c\u1ea7u t\u1ea1o n\u00e0y c\u00f3 hai ch\u00ednh s\u00e1ch \u0111\u00e1nh gi\u00e1 c\u00f9ng ng\u00f4n ng\u1eef v\u00e0 khung \u0111\u00e1nh gi\u00e1. M\u1ed7i ph\u1ea1m vi ch\u1ec9 \u0111\u01b0\u1ee3c c\u00f3 m\u1ed9t ch\u00ednh s\u00e1ch.");
    }
}
