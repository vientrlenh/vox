package com.sep.vox.application.port.input.usecase.user;

import com.sep.vox.domain.model.user.User;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.UserDto;
import com.sep.vox.domain.mapper.UserDtoMapper;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.UserMessages;

@Service
@RequiredArgsConstructor
public class ViewProfileUseCase implements IUseCase<Void, UserDto>{

    private final UserContextPort userContextPort;
    private final UserRepository userRepository;

    @Override
    public UserDto execute(Void input) {
        UUID userId = userContextPort.getCurrentAuthenticatedUserId();
        User user = userRepository.findByIdAndStatus(userId, UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException(UserMessages.REQUESTED_USER_WAS_NOT_FOUND));
        
        return UserDtoMapper.toUserDto(user);
    }
    
}
