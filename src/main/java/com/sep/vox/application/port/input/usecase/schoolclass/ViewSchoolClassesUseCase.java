package com.sep.vox.application.port.input.usecase.schoolclass;

import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.SchoolClassMessages;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolClass;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.query.schoolclass.ViewSchoolClassesQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.common.PageResult;
import com.sep.vox.domain.dto.SchoolClassDto;
import com.sep.vox.domain.mapper.SchoolClassDtoMapper;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.SchoolClassRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class ViewSchoolClassesUseCase implements IUseCase<ViewSchoolClassesQuery, PageResult<SchoolClassDto>> {

    private final SchoolClassRepository schoolClassRepository;
    private final UserRepository userRepository;
    private final SchoolRepository schoolRepository;
    private final UserContextPort userContextPort;
    private final SchoolUserRepository schoolUserRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResult<SchoolClassDto> execute(ViewSchoolClassesQuery input) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = findCurrentUser(currentUserId);
        UUID schoolId = getSchoolId(currentUser);
        validateSchool(schoolId);

        PageResult<SchoolClass> result = schoolClassRepository.findBySchoolId(
            schoolId,
            StringNormalization.trimAndCollapseSpaces(input.search()),
            input.status(),
            input.languageId(),
            input.schoolGradeId(),
            input.page(), 
            input.size()
        );
        return SchoolClassDtoMapper.toDtoPage(result);
    }

    private User findCurrentUser(UUID currentUserId) {
        User user = userRepository.findById(currentUserId)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolClassMessages.CURRENT_USER_NOT_FOUND));
        validateCurrentUserIsActive(user);
        return user;
    }

    private void validateCurrentUserIsActive(User currentUser) {
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new LocalizedIllegalArgumentException(SchoolClassMessages.CURRENT_USER_NOT_ACTIVE);
        }
    }

    private UUID getSchoolId(User currentUser) {
        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUser.getId())
            .orElseThrow(() -> new LocalizedIllegalArgumentException(SchoolClassMessages.CURRENT_USER_DOES_NOT_BELONG_ANY));
        return schoolUser.getSchoolId();
    }

    private void validateSchool(UUID schoolId) {
        School school = schoolRepository.findById(schoolId)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolClassMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) {
            throw new LocalizedIllegalArgumentException(SchoolClassMessages.SCHOOL_NOT_ACTIVE);
        }
    }
}
