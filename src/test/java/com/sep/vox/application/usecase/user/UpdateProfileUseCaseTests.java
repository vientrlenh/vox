package com.sep.vox.application.usecase.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sep.vox.application.exception.DataConflictException;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.port.input.command.user.UpdateProfileCommand;
import com.sep.vox.application.port.input.usecase.user.UpdateProfileUseCase;
import com.sep.vox.application.port.output.AvatarConfigPort;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.UserMessages;
import com.sep.vox.support.MessageTestSupport;

@ExtendWith(MockitoExtension.class)
class UpdateProfileUseCaseTests {

    @Mock
    private UserContextPort userContextPort;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AvatarConfigPort avatarConfigPort;

    @InjectMocks
    private UpdateProfileUseCase useCase;

    @Test
    void execute_throwsDuplicatedWhenTheRepositoryReportsADataConflict() {
        UUID callerId = UUID.randomUUID();
        User caller = User.builder().id(callerId).status(UserStatus.ACTIVE).build();
        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(callerId);
        when(userRepository.findByIdForUpdate(callerId)).thenReturn(Optional.of(caller));
        when(userRepository.findByPhone("0987654321")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new DataConflictException("unique violation", null));
        UpdateProfileCommand command = new UpdateProfileCommand(
            null, false, "0987654321", true, null, false, null, false, null, false);

        assertThatThrownBy(() -> useCase.execute(command))
            .isInstanceOf(ResourceDuplicatedException.class)
            .hasMessage(UserMessages.PHONE_NUMBER_ALREADY_EXISTS.key());
        assertThat(MessageTestSupport.text(UserMessages.PHONE_NUMBER_ALREADY_EXISTS, MessageTestSupport.ENGLISH)).isEqualTo("Phone number already exists");
        assertThat(MessageTestSupport.text(UserMessages.PHONE_NUMBER_ALREADY_EXISTS, MessageTestSupport.VIETNAMESE)).isEqualTo("S\u1ed1 \u0111i\u1ec7n tho\u1ea1i \u0111\u00e3 t\u1ed3n t\u1ea1i");
    }
}
