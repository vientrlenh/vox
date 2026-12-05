package com.sep.vox.application.port.input.usecase.schoolclassuser;

import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.SchoolClassUserMessages;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolClass;
import com.sep.vox.domain.model.school.SchoolClassUser;
import java.util.Objects;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.query.schoolclassuser.ViewSchoolClassUsersQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.common.PageResult;
import com.sep.vox.domain.dto.SchoolClassUserDto;
import com.sep.vox.domain.mapper.SchoolClassUserDtoMapper;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.repository.SchoolClassRepository;
import com.sep.vox.domain.repository.SchoolClassUserRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class ViewSchoolClassUsersUseCase implements IUseCase<ViewSchoolClassUsersQuery, PageResult<SchoolClassUserDto>> {

    private final SchoolClassUserRepository schoolClassUserRepository;
    private final SchoolClassRepository schoolClassRepository;
    private final UserRepository userRepository;
    private final SchoolRepository schoolRepository;
    private final UserContextPort userContextPort;
    private final SchoolUserRepository schoolUserRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResult<SchoolClassUserDto> execute(ViewSchoolClassUsersQuery input) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        if (!userRepository.existsByIdAndStatus(currentUserId, UserStatus.ACTIVE)) {
            throw new UnauthorizedException(SchoolClassUserMessages.USER_STATUS_INVALID);
        }
        UUID schoolId = getSchoolId(currentUserId);
        validateSchool(schoolId);
        validateSchoolClass(input.schoolClassId(), schoolId);

        PageResult<SchoolClassUser> result = schoolClassUserRepository.findBySchoolClassId(input.schoolClassId(), input.page(), input.size());

        return SchoolClassUserDtoMapper.toSchoolClassUserDtoPage(result);
    }

    private UUID getSchoolId(UUID userId) {
        SchoolUser schoolUser = schoolUserRepository.findByUserId(userId)
            .orElseThrow(() -> new LocalizedIllegalArgumentException(SchoolClassUserMessages.CURRENT_USER_DOES_NOT_BELONG_ANY));
        return schoolUser.getSchoolId();
    }

    private void validateSchool(UUID schoolId) {
        School school = schoolRepository.findById(schoolId)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolClassUserMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.SCHOOL_NOT_ACTIVE);
        }
    }

    private void validateSchoolClass(UUID schoolClassId, UUID schoolId) {
        SchoolClass schoolClass = schoolClassRepository.findById(schoolClassId)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolClassUserMessages.CLASS_NOT_FOUND));
        if (!Objects.equals(schoolClass.getSchoolId(), schoolId)) {
            throw new ResourceNotFoundException(SchoolClassUserMessages.CLASS_NOT_FOUND);
        }
    }

}
