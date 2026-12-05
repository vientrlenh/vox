package com.sep.vox.application.port.input.usecase.user;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.user.UpdatePreferredLanguageCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.UserDto;
import com.sep.vox.domain.mapper.UserDtoMapper;
import com.sep.vox.domain.model.user.PreferredLanguage;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.UserMessages;

import lombok.RequiredArgsConstructor;

/**
 * Saves the caller's own preferred language. The command has no user id: the caller always comes from
 * {@code UserContextPort}, and the caller's row is locked so concurrent updates apply one after the other
 * (last write wins). A saved value is never cleared, so a null language is refused before anything is read.
 */
@Service
@RequiredArgsConstructor
public class UpdatePreferredLanguageUseCase implements IUseCase<UpdatePreferredLanguageCommand, UserDto> {

    private final UserContextPort userContextPort;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public UserDto execute(UpdatePreferredLanguageCommand input) {
        PreferredLanguage requested = input.preferredLanguage();
        if (requested == null) {
            throw new LocalizedIllegalArgumentException(UserMessages.PREFERRED_LANGUAGE_MUST_NOT_EMPTY);
        }

        User target = lockActiveCaller(userContextPort.getCurrentAuthenticatedUserId());
        if (target.getPreferredLanguage() == requested) {
            return UserDtoMapper.toUserDto(target);
        }

        target.changePreferredLanguage(requested);
        userRepository.saveAndFlush(target);
        return UserDtoMapper.toUserDto(target);
    }

    private User lockActiveCaller(UUID callerId) {
        User target = userRepository.findByIdForUpdate(callerId)
            .orElseThrow(() -> new ResourceNotFoundException(UserMessages.USER_NOT_FOUND));
        if (target.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException(UserMessages.ACCOUNT_NOT_ACTIVE);
        }
        return target;
    }
}
