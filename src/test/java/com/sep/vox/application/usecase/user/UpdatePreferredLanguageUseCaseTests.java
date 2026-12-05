package com.sep.vox.application.usecase.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.schooluser.UpdateSchoolUserCommand;
import com.sep.vox.application.port.input.command.user.UpdatePreferredLanguageCommand;
import com.sep.vox.application.port.input.command.user.UpdateProfileCommand;
import com.sep.vox.application.port.input.usecase.user.UpdatePreferredLanguageUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.UserDto;
import com.sep.vox.domain.model.user.PreferredLanguage;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.UserMessages;
import com.sep.vox.support.MessageTestSupport;

@ExtendWith(MockitoExtension.class)
class UpdatePreferredLanguageUseCaseTests {

    @Mock
    private UserContextPort userContextPort;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UpdatePreferredLanguageUseCase useCase;

    private User activeCaller(UUID id, PreferredLanguage saved) {
        User caller = User.builder().id(id).status(UserStatus.ACTIVE).preferredLanguage(saved).build();
        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(id);
        when(userRepository.findByIdForUpdate(id)).thenReturn(Optional.of(caller));
        return caller;
    }

    @Test
    @DisplayName("TC-0014: unset language moves to vi, then vi to en, with one saveAndFlush each")
    void execute_savesTheNewLanguageAndReturnsItsCode() {
        UUID id = UUID.randomUUID();
        User caller = activeCaller(id, null);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));

        UserDto first = useCase.execute(new UpdatePreferredLanguageCommand(PreferredLanguage.VI));
        UserDto second = useCase.execute(new UpdatePreferredLanguageCommand(PreferredLanguage.EN));

        assertThat(first.preferredLanguage()).isEqualTo("vi");
        assertThat(second.preferredLanguage()).isEqualTo("en");
        assertThat(caller.getPreferredLanguage()).isEqualTo(PreferredLanguage.EN);
        verify(userRepository, times(2)).saveAndFlush(caller);
    }

    @Test
    @DisplayName("TC-0013: saving the language already saved returns it without saveAndFlush")
    void execute_skipsTheSaveWhenTheLanguageIsUnchanged() {
        activeCaller(UUID.randomUUID(), PreferredLanguage.VI);

        UserDto result = useCase.execute(new UpdatePreferredLanguageCommand(PreferredLanguage.VI));

        assertThat(result.preferredLanguage()).isEqualTo("vi");
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    @DisplayName("TC-0011 (use case half): a null language is refused and nothing is read or saved")
    void execute_refusesANullLanguageBeforeAnyRead() {
        assertThatThrownBy(() -> useCase.execute(new UpdatePreferredLanguageCommand(null)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(UserMessages.PREFERRED_LANGUAGE_MUST_NOT_EMPTY.key());
        assertThat(MessageTestSupport.text(UserMessages.PREFERRED_LANGUAGE_MUST_NOT_EMPTY, MessageTestSupport.ENGLISH)).isEqualTo("Preferred language must not be empty");
        assertThat(MessageTestSupport.text(UserMessages.PREFERRED_LANGUAGE_MUST_NOT_EMPTY, MessageTestSupport.VIETNAMESE)).isEqualTo("Ng\u00f4n ng\u1eef \u01b0a th\u00edch kh\u00f4ng \u0111\u01b0\u1ee3c \u0111\u1ec3 tr\u1ed1ng");

        verifyNoInteractions(userRepository, userContextPort);
    }

    @Test
    @DisplayName("TC-0016: only the caller's own row is locked, read and saved")
    void execute_locksOnlyTheCallersRow() {
        UUID id = UUID.randomUUID();
        User caller = activeCaller(id, PreferredLanguage.VI);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));

        useCase.execute(new UpdatePreferredLanguageCommand(PreferredLanguage.EN));

        verify(userRepository).findByIdForUpdate(id);
        verify(userRepository).saveAndFlush(caller);
        verifyNoMoreInteractions(userRepository);
        assertThat(Arrays.stream(UpdatePreferredLanguageCommand.class.getRecordComponents()).map(c -> c.getName()))
            .containsExactly("preferredLanguage");
    }

    @Test
    @DisplayName("TC-0017 (structural half): no other update command carries a preferredLanguage component")
    void otherUpdateCommands_haveNoPreferredLanguageComponent() {
        assertThat(Arrays.stream(UpdateSchoolUserCommand.class.getRecordComponents()).map(c -> c.getName()))
            .doesNotContain("preferredLanguage");
        assertThat(Arrays.stream(UpdateProfileCommand.class.getRecordComponents()).map(c -> c.getName()))
            .doesNotContain("preferredLanguage");
    }

    @Test
    @DisplayName("TC-0018 and TC-0022: only the language and nothing else on the caller changes")
    void execute_changesOnlyThePreferredLanguage() {
        UUID id = UUID.randomUUID();
        User caller = activeCaller(id, PreferredLanguage.EN);
        caller.setAddress("1 Main St");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));

        UserDto result = useCase.execute(new UpdatePreferredLanguageCommand(PreferredLanguage.VI));

        assertThat(result.preferredLanguage()).isEqualTo("vi");
        assertThat(result.address()).isEqualTo("1 Main St");
        assertThat(result.id()).isEqualTo(id);
        assertThat(caller.getStatus()).isEqualTo(UserStatus.ACTIVE);
        verify(userContextPort).getCurrentAuthenticatedUserId();
        verifyNoMoreInteractions(userContextPort);
    }

    @Test
    @DisplayName("TC-0023: a non-active account is refused with ForbiddenException and not saved")
    void execute_refusesANonActiveCaller() {
        UUID id = UUID.randomUUID();
        User caller = User.builder().id(id).status(UserStatus.DISABLED).build();
        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(id);
        when(userRepository.findByIdForUpdate(id)).thenReturn(Optional.of(caller));

        assertThatThrownBy(() -> useCase.execute(new UpdatePreferredLanguageCommand(PreferredLanguage.EN)))
            .isInstanceOf(ForbiddenException.class);

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    @DisplayName("TC-0024: a missing caller row is refused with ResourceNotFoundException")
    void execute_refusesAMissingCallerRow() {
        UUID id = UUID.randomUUID();
        when(userContextPort.getCurrentAuthenticatedUserId()).thenReturn(id);
        when(userRepository.findByIdForUpdate(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new UpdatePreferredLanguageCommand(PreferredLanguage.EN)))
            .isInstanceOf(ResourceNotFoundException.class);

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }
}
