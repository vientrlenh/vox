package com.sep.vox.application.port.input.usecase.schooluser;

import com.sep.vox.domain.model.school.SchoolUser;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.query.schooluser.ViewSchoolUserDetailsQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.SchoolUserDto;
import com.sep.vox.domain.mapper.SchoolUserDtoMapper;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.SchoolUserMessages;

@Service
@RequiredArgsConstructor
public class ViewSchoolUserDetailsUseCase implements IUseCase<ViewSchoolUserDetailsQuery, SchoolUserDto> {

    private final UserContextPort userContextPort;
    private final UserRepository userRepository;
    private final SchoolUserRepository schoolUserRepository;

    @Override
    @Transactional(readOnly = true)
    public SchoolUserDto execute(ViewSchoolUserDetailsQuery input) {
        UUID callerId = userContextPort.getCurrentAuthenticatedUserId();

        if (!userRepository.existsByIdAndStatus(callerId, UserStatus.ACTIVE)) {
            throw new UnauthorizedException(SchoolUserMessages.USER_STATUS_INVALID);
        }

        if (!userContextPort.isSystemAdmin() && !schoolUserRepository.existsBySchoolIdAndUserId(input.schoolId(), callerId)) {
            throw new ForbiddenException(SchoolUserMessages.ACCESS_PERMISSION_INVALID);
        }

        // An admin may also see deactivated (DISABLED) users -- the FE has a "Show deactivated users" filter and
        // allows viewing their details. Access is already restricted to SCHOOL_ADMIN/SYSTEM_ADMIN above.
        SchoolUser schoolUser = schoolUserRepository.findBySchoolIdAndUserId(input.schoolId(), input.userId())
            .orElseThrow(() -> new ResourceNotFoundException(SchoolUserMessages.REQUESTED_SCHOOL_USER_WAS_NOT_FOUND));

        return SchoolUserDtoMapper.toSchoolUserDto(schoolUser);
    }
}
