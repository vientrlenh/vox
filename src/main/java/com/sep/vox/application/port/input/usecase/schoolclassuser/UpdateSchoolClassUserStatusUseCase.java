package com.sep.vox.application.port.input.usecase.schoolclassuser;

import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.SchoolClassUserMessages;
import com.sep.vox.domain.model.school.School;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.schoolclassuser.UpdateSchoolClassUserStatusCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.application.response.input.schoolclassuser.UpdateSchoolClassUserStatusResponse;
import com.sep.vox.domain.model.school.SchoolClass;
import com.sep.vox.domain.model.school.SchoolClassStatus;
import com.sep.vox.domain.model.school.SchoolClassUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.repository.SchoolClassRepository;
import com.sep.vox.domain.repository.SchoolClassUserRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class UpdateSchoolClassUserStatusUseCase implements IUseCase<UpdateSchoolClassUserStatusCommand, UpdateSchoolClassUserStatusResponse> {

    private final SchoolClassUserRepository schoolClassUserRepository;
    private final SchoolClassRepository schoolClassRepository;
    private final SchoolRepository schoolRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final SchoolUserRepository schoolUserRepository;

    @Override
    @Transactional
    public UpdateSchoolClassUserStatusResponse execute(UpdateSchoolClassUserStatusCommand input) {
        validateCommand(input);
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = findCurrentUser(currentUserId);
        UUID schoolId = getSchoolId(currentUser);

        validateRequestedSchool(input.schoolId(), schoolId);
        validateSchool(schoolId);
        validateSchoolClass(input.classId(), schoolId);
        validateTargetUser(input.userId(), schoolId);
        SchoolClassUser membership = findMembership(input.userId(), input.classId());

        if (input.isActive()) {
            activate(membership);
        } else {
            deactivate(membership);
        }

        return new UpdateSchoolClassUserStatusResponse(input.classId());
    }

    private void validateCommand(UpdateSchoolClassUserStatusCommand input) {
        if (input.schoolId() == null) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.SCHOOL_MUST_NOT_EMPTY);
        }
        if (input.classId() == null) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.CLASS_MUST_NOT_EMPTY);
        }
        if (input.userId() == null) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.USER_MUST_NOT_EMPTY);
        }
    }

    private void activate(SchoolClassUser membership) {
        if (!membership.isActive() || membership.getLeftAt() != null) {
            membership.activate();
            schoolClassUserRepository.save(membership);
        }
    }

    private void deactivate(SchoolClassUser membership) {
        if (membership.isActive()) {
            membership.deactivate(Instant.now());
            schoolClassUserRepository.save(membership);
        }
    }

    private User findCurrentUser(UUID currentUserId) {
        User user = userRepository.findById(currentUserId)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolClassUserMessages.CURRENT_USER_NOT_FOUND));
        validateCurrentUserIsActive(user);
        return user;
    }

    private void validateCurrentUserIsActive(User currentUser) {
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.CURRENT_USER_NOT_ACTIVE);
        }
    }

    private UUID getSchoolId(User currentUser) {
        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUser.getId())
            .orElseThrow(() -> new LocalizedIllegalArgumentException(SchoolClassUserMessages.CURRENT_USER_DOES_NOT_BELONG_ANY));
        return schoolUser.getSchoolId();
    }

    private void validateRequestedSchool(UUID requestedSchoolId, UUID currentSchoolId) {
        if (!Objects.equals(requestedSchoolId, currentSchoolId)) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.SCHOOL_DOES_NOT_MATCH_CURRENT_USER);
        }
    }

    private void validateSchool(UUID schoolId) {
        School school = schoolRepository.findById(schoolId)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolClassUserMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.SCHOOL_NOT_ACTIVE);
        }
    }

    private SchoolClass validateSchoolClass(UUID classId, UUID schoolId) {
        SchoolClass schoolClass = schoolClassRepository.findById(classId)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolClassUserMessages.CLASS_NOT_FOUND));
        if (!Objects.equals(schoolClass.getSchoolId(), schoolId)) {
            throw new ResourceNotFoundException(SchoolClassUserMessages.CLASS_NOT_FOUND);
        }
        if (schoolClass.getStatus() != SchoolClassStatus.ACTIVE) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.CLASS_NOT_ACTIVE);
        }
        return schoolClass;
    }

    private void validateTargetUser(UUID userId, UUID schoolId) {
        User targetUser = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolClassUserMessages.USER_NOT_FOUND));
        if (targetUser.getStatus() != UserStatus.ACTIVE) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.USER_NOT_ACTIVE);
        }
        SchoolUser targetSchoolUser = schoolUserRepository.findByUserId(targetUser.getId()).orElse(null);
        if (!Objects.equals(targetSchoolUser != null ? targetSchoolUser.getSchoolId() : null, schoolId)) {
            throw new LocalizedIllegalArgumentException(SchoolClassUserMessages.USER_DOES_NOT_BELONG_CURRENT_SCHOOL);
        }
    }

    private SchoolClassUser findMembership(UUID userId, UUID classId) {
        return schoolClassUserRepository.findByUserIdAndSchoolClassId(userId, classId)
            .orElseThrow(() -> new ResourceNotFoundException(SchoolClassUserMessages.USER_NOT_FOUND_CLASS));
    }
}
