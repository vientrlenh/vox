package com.sep.vox.application.usecase.framework;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sep.vox.application.exception.DataConflictException;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.port.input.command.framework.CreateFrameworkCommand;
import com.sep.vox.application.port.input.usecase.framework.CreateFrameworkUseCase;
import com.sep.vox.domain.model.framework.Framework;
import com.sep.vox.domain.repository.FrameworkRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.support.MessageTestSupport;

@ExtendWith(MockitoExtension.class)
class CreateFrameworkUseCaseTests {

    @Mock
    private FrameworkRepository frameworkRepository;

    @InjectMocks
    private CreateFrameworkUseCase useCase;

    @Test
    void execute_throwsDuplicatedWhenTheRepositoryReportsADataConflict() {
        when(frameworkRepository.save(any(Framework.class))).thenThrow(new DataConflictException("unique violation", null));
        CreateFrameworkCommand command = new CreateFrameworkCommand("CEFR", "CEFR framework", "Description", true);

        assertThatThrownBy(() -> useCase.execute(command))
            .isInstanceOf(ResourceDuplicatedException.class)
            .hasMessage(FrameworkMessages.FRAMEWORK_CODE_ALREADY_EXISTS.key());
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.FRAMEWORK_CODE_ALREADY_EXISTS, MessageTestSupport.ENGLISH)).isEqualTo("Framework code already exists");
        org.assertj.core.api.Assertions.assertThat(MessageTestSupport.text(FrameworkMessages.FRAMEWORK_CODE_ALREADY_EXISTS, MessageTestSupport.VIETNAMESE)).isEqualTo("M\u00e3 khung \u0111\u00e1nh gi\u00e1 \u0111\u00e3 t\u1ed3n t\u1ea1i.");
    }
}
