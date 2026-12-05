package com.sep.vox.application.usecase.rubricschool;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sep.vox.application.exception.DataConflictException;
import com.sep.vox.application.port.input.command.rubricschool.CreateSchoolRubricCriteriaCommand;
import com.sep.vox.application.port.input.usecase.rubricschool.CreateSchoolRubricCriterionUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.RubricCriterionRepository;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.RubricSchoolMessages;
import com.sep.vox.support.MessageTestSupport;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class CreateSchoolRubricCriterionUseCaseTests {

    private final UUID userId = UUID.randomUUID();
    private final UUID schoolId = UUID.randomUUID();
    private final UUID versionId = UUID.randomUUID();
    private final UUID rubricId = UUID.randomUUID();
    private final UUID frameworkCriterionId = UUID.randomUUID();

    @Mock
    private RubricCriterionRepository rubricCriterionRepository;

    @Mock
    private RubricVersionRepository rubricVersionRepository;

    @Mock
    private RubricRepository rubricRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserContextPort userContextPort;

    @Mock
    private SchoolRepository schoolRepository;

    @Mock
    private SchoolUserRepository schoolUserRepository;

    @InjectMocks
    private CreateSchoolRubricCriterionUseCase useCase;

    @Test
    void execute_throwsIllegalStateWhenTheRepositoryReportsADataConflict() {
        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).status(UserStatus.ACTIVE).build()));
        when(rubricVersionRepository.findById(versionId)).thenReturn(Optional.of(RubricVersion.builder()
            .id(versionId).rubricId(rubricId).status(RubricStatus.DRAFT)
            .scoringScaleMin(BigDecimal.ZERO).scoringScaleMax(BigDecimal.TEN).build()));
        when(rubricRepository.findById(rubricId)).thenReturn(Optional.of(Rubric.builder()
            .id(rubricId).ownerType(RubricOwnerType.SCHOOL).schoolId(schoolId).build()));
        when(schoolUserRepository.findByUserId(userId))
            .thenReturn(Optional.of(SchoolUser.builder().schoolId(schoolId).userId(userId).build()));
        when(schoolRepository.findById(schoolId)).thenReturn(Optional.of(School.builder().active(true).build()));
        when(rubricCriterionRepository.findByRubricVersionId(versionId)).thenReturn(List.of());
        doThrow(new DataConflictException("unique violation", null)).when(rubricCriterionRepository).saveAll(any());
        CreateSchoolRubricCriteriaCommand command = new CreateSchoolRubricCriteriaCommand(schoolId, versionId, List.of(new CreateSchoolRubricCriteriaCommand.CriterionItemCommand(frameworkCriterionId, "FLUENCY", "Fluency", null, null,
                null, BigDecimal.ZERO, BigDecimal.TEN, 1, true)));

        assertThatThrownBy(() -> useCase.execute(command))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(RubricSchoolMessages.DATA_SAVE_ERROR_CRITERION_CODE_FRAMEWORK.key());
        assertThat(MessageTestSupport.text(RubricSchoolMessages.DATA_SAVE_ERROR_CRITERION_CODE_FRAMEWORK, MessageTestSupport.ENGLISH)).isEqualTo("Data save error: the criterion code, Framework or order already exists in this version.");
        assertThat(MessageTestSupport.text(RubricSchoolMessages.DATA_SAVE_ERROR_CRITERION_CODE_FRAMEWORK, MessageTestSupport.VIETNAMESE)).isEqualTo("L\u1ed7i l\u01b0u d\u1eef li\u1ec7u: m\u00e3 ti\u00eau ch\u00ed, khung \u0111\u00e1nh gi\u00e1 ho\u1eb7c th\u1ee9 t\u1ef1 \u0111\u00e3 t\u1ed3n t\u1ea1i trong phi\u00ean b\u1ea3n n\u00e0y.");
    }
}
