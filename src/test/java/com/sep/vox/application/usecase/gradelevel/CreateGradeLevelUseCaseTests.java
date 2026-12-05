package com.sep.vox.application.usecase.gradelevel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sep.vox.application.exception.DataConflictException;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.port.input.command.gradelevel.CreateGradeLevelCommand;
import com.sep.vox.application.port.input.usecase.gradelevel.CreateGradeLevelUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.gradelevel.GradeLevel;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.GradeLevelRepository;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.GradeLevelMessages;
import com.sep.vox.support.MessageTestSupport;

@ExtendWith(MockitoExtension.class)
class CreateGradeLevelUseCaseTests {

    @Mock
    private GradeLevelRepository gradeLevelRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserContextPort userContextPort;

    @InjectMocks
    private CreateGradeLevelUseCase useCase;

    @Test
    void execute_throwsDuplicatedWhenTheRepositoryReportsADataConflict() {
        UUID adminId = UUID.randomUUID();
        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(adminId);
        when(userRepository.existsByIdAndStatus(adminId, UserStatus.ACTIVE)).thenReturn(true);
        when(userContextPort.isSystemAdmin()).thenReturn(true);
        when(gradeLevelRepository.save(any(GradeLevel.class))).thenThrow(new DataConflictException("unique violation", null));
        CreateGradeLevelCommand command = new CreateGradeLevelCommand("grade10", "Grade 10", "Tenth grade", 10);

        assertThatThrownBy(() -> useCase.execute(command))
            .isInstanceOf(ResourceDuplicatedException.class)
            .hasMessage(GradeLevelMessages.GRADE_LEVEL_CODE_OR_ORDER_ALREADY.key());
        assertThat(MessageTestSupport.text(GradeLevelMessages.GRADE_LEVEL_CODE_OR_ORDER_ALREADY, MessageTestSupport.ENGLISH)).isEqualTo("Grade level code or order already exists.");
        assertThat(MessageTestSupport.text(GradeLevelMessages.GRADE_LEVEL_CODE_OR_ORDER_ALREADY, MessageTestSupport.VIETNAMESE)).isEqualTo("M\u00e3 ho\u1eb7c th\u1ee9 t\u1ef1 kh\u1ed1i l\u1edbp \u0111\u00e3 t\u1ed3n t\u1ea1i.");
    }
}
