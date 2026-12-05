package com.sep.vox.application.usecase.schoolgrade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.sep.vox.domain.message.SchoolGradeMessages;
import com.sep.vox.support.MessageTestSupport;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.sep.vox.application.exception.DataConflictException;
import com.sep.vox.application.port.input.command.schoolgrade.CreateSchoolGradeCommand;
import com.sep.vox.application.port.input.usecase.schoolgrade.CreateSchoolGradeUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.school.SchoolGrade;
import com.sep.vox.domain.model.gradelevel.GradeLevel;
import com.sep.vox.domain.model.gradelevel.GradeLevelStatus;
import com.sep.vox.domain.model.school.SchoolGradeStatus;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.GradeLevelRepository;
import com.sep.vox.domain.repository.SchoolGradeRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;

class CreateSchoolGradeUseCaseTests {

    private SchoolGradeRepository schoolGradeRepository;
    private GradeLevelRepository gradeLevelRepository;
    private UserRepository userRepository;
    private SchoolUserRepository schoolUserRepository;
    private UserContextPort userContextPort;
    private CreateSchoolGradeUseCase useCase;

    private final UUID currentUserId = UUID.randomUUID();
    private final UUID schoolId = UUID.randomUUID();
    private final UUID gradeLevelId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        schoolGradeRepository = mock(SchoolGradeRepository.class);
        gradeLevelRepository = mock(GradeLevelRepository.class);
        userRepository = mock(UserRepository.class);
        schoolUserRepository = mock(SchoolUserRepository.class);
        userContextPort = mock(UserContextPort.class);
        useCase = new CreateSchoolGradeUseCase(
            schoolGradeRepository,
            gradeLevelRepository,
            userRepository,
            schoolUserRepository,
            userContextPort
        );
        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(currentUserId);
        when(userRepository.existsByIdAndStatus(currentUserId, UserStatus.ACTIVE)).thenReturn(true);
        when(schoolUserRepository.findSchoolIdByUserId(currentUserId)).thenReturn(Optional.of(schoolId));
    }

    @Test
    void should_create_grade_with_active_status() {
        GradeLevel gradeLevel = GradeLevel.builder()
            .id(gradeLevelId)
            .code("K1")
            .name("Khối 1")
            .description("desc")
            .order(1)
            .status(GradeLevelStatus.ACTIVE)
            .build();
        when(gradeLevelRepository.findById(gradeLevelId)).thenReturn(Optional.of(gradeLevel));
        when(schoolGradeRepository.existsBySchoolIdAndGradeLevelIdAndCode(any(), any(), any())).thenReturn(false);
        when(schoolGradeRepository.save(any(SchoolGrade.class))).thenAnswer(invocation -> {
            SchoolGrade toSave = invocation.getArgument(0);
            toSave.setId(UUID.randomUUID());
            return toSave;
        });

        CreateSchoolGradeCommand command = new CreateSchoolGradeCommand(
            schoolId, gradeLevelId, "nh2024", "Năm học 2024", "desc",
            LocalDate.of(2024, 9, 1), LocalDate.of(2025, 6, 30));
        useCase.execute(command);

        ArgumentCaptor<SchoolGrade> captor = ArgumentCaptor.forClass(SchoolGrade.class);
        org.mockito.Mockito.verify(schoolGradeRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(SchoolGradeStatus.ACTIVE);
    }

    @Test
    void should_throw_duplicated_when_repository_reports_a_data_conflict() {
        GradeLevel gradeLevel = GradeLevel.builder()
            .id(gradeLevelId)
            .code("K1")
            .name("Khối 1")
            .order(1)
            .status(GradeLevelStatus.ACTIVE)
            .build();
        when(gradeLevelRepository.findById(gradeLevelId)).thenReturn(Optional.of(gradeLevel));
        when(schoolGradeRepository.existsBySchoolIdAndGradeLevelIdAndCode(any(), any(), any())).thenReturn(false);
        when(schoolGradeRepository.save(any(SchoolGrade.class))).thenThrow(new DataConflictException("unique violation", null));
        CreateSchoolGradeCommand command = new CreateSchoolGradeCommand(
            schoolId, gradeLevelId, "nh2024", "Năm học 2024", "desc",
            LocalDate.of(2024, 9, 1), LocalDate.of(2025, 6, 30));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> useCase.execute(command))
            .isInstanceOf(com.sep.vox.application.exception.ResourceDuplicatedException.class)
            .hasMessage(SchoolGradeMessages.SCHOOL_YEAR_CODE_ALREADY_EXISTS_GRADE.key());
        assertThat(MessageTestSupport.text(SchoolGradeMessages.SCHOOL_YEAR_CODE_ALREADY_EXISTS_GRADE, MessageTestSupport.ENGLISH)).isEqualTo("The school year code already exists in this grade level.");
        assertThat(MessageTestSupport.text(SchoolGradeMessages.SCHOOL_YEAR_CODE_ALREADY_EXISTS_GRADE, MessageTestSupport.VIETNAMESE)).isEqualTo("M\u00e3 n\u0103m h\u1ecdc \u0111\u00e3 t\u1ed3n t\u1ea1i trong kh\u1ed1i l\u1edbp n\u00e0y.");
    }
}
