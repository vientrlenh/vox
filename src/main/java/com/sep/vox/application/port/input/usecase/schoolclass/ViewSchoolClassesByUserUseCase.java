package com.sep.vox.application.port.input.usecase.schoolclass;

import com.sep.vox.domain.message.SchoolClassMessages;
import com.sep.vox.domain.model.school.SchoolClass;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.query.schoolclass.ViewSchoolClassesByUserQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.common.PageResult;
import com.sep.vox.domain.dto.SchoolClassDto;
import com.sep.vox.domain.mapper.SchoolClassDtoMapper;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.SchoolClassRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class ViewSchoolClassesByUserUseCase implements IUseCase<ViewSchoolClassesByUserQuery, PageResult<SchoolClassDto>> {

    private final UserContextPort userContextPort;
    private final UserRepository userRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final SchoolClassRepository schoolClassRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResult<SchoolClassDto> execute(ViewSchoolClassesByUserQuery input) {
        UUID callerId = userContextPort.getCurrentAuthenticatedUserId();

        if (!userRepository.existsByIdAndStatus(callerId, UserStatus.ACTIVE)) {
            throw new UnauthorizedException(SchoolClassMessages.USER_STATUS_INVALID);
        }
        if (!schoolUserRepository.existsBySchoolIdAndUserId(input.schoolId(), callerId)) {
            throw new ForbiddenException(SchoolClassMessages.ACCESS_PERMISSION_INVALID);
        }
        if (!schoolUserRepository.existsBySchoolIdAndUserId(input.schoolId(), input.userId())) {
            throw new ResourceNotFoundException(SchoolClassMessages.USER_NOT_FOUND_SCHOOL);
        }

        PageResult<SchoolClass> schoolClassesPage = schoolClassRepository.findByUserId(
            input.schoolId(),
            input.userId(),
            input.status(),
            input.page(),
            input.size()
        );

        return SchoolClassDtoMapper.toDtoPage(schoolClassesPage);
    }
}
