package com.sep.vox.application.port.input.usecase.rubricschool;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.query.rubricschool.ViewSchoolRubricDetailsQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.RubricDto;
import com.sep.vox.domain.mapper.RubricDtoMapper;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.sep.vox.domain.message.RubricSchoolMessages;

@Service
@RequiredArgsConstructor
public class ViewSchoolRubricDetailsUseCase implements IUseCase<ViewSchoolRubricDetailsQuery, RubricDto> {

    private final RubricRepository rubricRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final SchoolRepository schoolRepository;
    private final SchoolUserRepository schoolUserRepository;

    @Override
    @Transactional(readOnly = true)
    public RubricDto execute(ViewSchoolRubricDetailsQuery query) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(RubricSchoolMessages.ACCOUNT_DOES_NOT_EXIST));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(RubricSchoolMessages.ACCOUNT_LOCKED);
        }

        Rubric rubric = rubricRepository.findById(query.rubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.RUBRIC_NOT_FOUND_2));
        requireOwnedBySchoolOfUser(rubric, query, currentUserId);
        requireActiveSchool(query.schoolId());

        return RubricDtoMapper.toRubricDto(rubric);
    }

    // Security gate based on SchoolUser.
    private void requireOwnedBySchoolOfUser(Rubric rubric, ViewSchoolRubricDetailsQuery query, UUID currentUserId) {
        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new ForbiddenException(RubricSchoolMessages.YOUR_ACCOUNT_NOT_LINKED_ANY_SCHOOL));
        if (rubric.getOwnerType() != RubricOwnerType.SCHOOL ||
                !rubric.getSchoolId().equals(query.schoolId()) ||
                !schoolUser.getSchoolId().equals(rubric.getSchoolId())) {
            throw new ForbiddenException(RubricSchoolMessages.SECURITY_YOU_NOT_ALLOWED_VIEW_RUBRIC);
        }
    }

    private void requireActiveSchool(UUID schoolId) {
        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException(RubricSchoolMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) {
            throw new ForbiddenException(RubricSchoolMessages.ACTION_DENIED_SCHOOL_DISABLED);
        }
    }
}