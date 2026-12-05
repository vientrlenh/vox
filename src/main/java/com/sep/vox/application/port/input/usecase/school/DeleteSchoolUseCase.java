package com.sep.vox.application.port.input.usecase.school;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.school.DeleteSchoolCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolClassStatus;
import com.sep.vox.domain.model.school.SchoolGradeStatus;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.*;
import com.sep.vox.domain.message.SchoolMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DeleteSchoolUseCase implements IUseCase<DeleteSchoolCommand, UUID> {

    private final SchoolRepository schoolRepository;
    private final SchoolGradeRepository schoolGradeRepository;
    private final SchoolClassRepository schoolClassRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final SchoolRoomRepository schoolRoomRepository;

    // Remember to inject the Grade and Class repositories here as well

    @Override
    @Transactional // Required so the data is locked
    public UUID execute(DeleteSchoolCommand command) {

        // Lock the school data (avoids a clash when someone is updating it)
        School school = schoolRepository.findById(command.id())
                .orElseThrow(() -> new ResourceNotFoundException(SchoolMessages.NO_SCHOOL_FOUND_ID));

        requireActiveCurrentUser();

        if (!school.isActive()) {
            throw new LocalizedIllegalArgumentException(SchoolMessages.SCHOOL_WAS_ALREADY_DEACTIVATED_DELETED);
        }

        rejectWhenSchoolHasActiveDependencies(school);

        school.setActive(false);

        schoolRepository.save(school);

        return school.getId();
    }

    private void requireActiveCurrentUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(SchoolMessages.YOUR_ACCOUNT_WAS_NOT_FOUND));

        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(SchoolMessages.YOUR_ACCOUNT_LOCKED);
        }
    }

    private void rejectWhenSchoolHasActiveDependencies(School school) {
        boolean hasActiveRooms = schoolRoomRepository.existsBySchoolIdAndIsActive(school.getId(), true);
        if (hasActiveRooms) {
            throw new LocalizedIllegalArgumentException(SchoolMessages.CANNOT_DELETE_SCHOOL_STILL_ACTIVE_ROOMS);
        }

        boolean hasActiveGrades = schoolGradeRepository.existsBySchoolIdAndStatus(school.getId(), SchoolGradeStatus.ACTIVE.name());
        if (hasActiveGrades) {
            throw new LocalizedIllegalArgumentException(SchoolMessages.CANNOT_DELETE_SCHOOL_STILL_ACTIVE_GRADES);
        }

        boolean hasActiveClasses = schoolClassRepository.existsBySchoolIdAndStatus(school.getId(), SchoolClassStatus.ACTIVE.name());
        if (hasActiveClasses) {
            throw new LocalizedIllegalArgumentException(SchoolMessages.CANNOT_DELETE_SCHOOL_STILL_ACTIVE_CLASSES);
        }
    }
}