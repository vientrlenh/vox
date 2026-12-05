package com.sep.vox.application.port.input.usecase.schoolroom;

import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.SchoolRoomMessages;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.schoolroom.DeleteSchoolRoomCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.school.SchoolRoom;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.SchoolRoomRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DeleteSchoolRoomUseCase implements IUseCase<DeleteSchoolRoomCommand, Void> {

    private final SchoolRoomRepository schoolRoomRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public Void execute(DeleteSchoolRoomCommand command) {

        requireCallerMayDeleteRoomsOf(command.schoolId());

        SchoolRoom room = schoolRoomRepository.findById(command.id())
                .orElseThrow(() -> new ResourceNotFoundException(SchoolRoomMessages.NO_ROOM_FOUND_GIVEN_ID));

        // SECURITY GUARD 2: the room must really belong to this school
        if (!room.getSchoolId().equals(command.schoolId())) {
            throw new ForbiddenException(SchoolRoomMessages.SECURITY_ROOM_DOES_NOT_BELONG_SPECIFIED);
        }

        // Soft delete
        if (!room.isActive()) {
            throw new LocalizedIllegalArgumentException(SchoolRoomMessages.ROOM_WAS_ALREADY_DELETED_DEACTIVATED);
        }

        room.setActive(false); // Switch the status to false

        schoolRoomRepository.save(room);

        return null;
    }

    private void requireCallerMayDeleteRoomsOf(UUID schoolId) {
        // exists call instead of loading the user, for performance
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        if (!userRepository.existsByIdAndStatus(currentUserId, UserStatus.ACTIVE)) {
            throw new UnauthorizedException(SchoolRoomMessages.YOUR_ACCOUNT_DOES_NOT_EXIST_OR);
        }

        // SECURITY GUARD 1: check the school user's rights
        Optional<SchoolUser> schoolUserOpt = schoolUserRepository.findByUserId(currentUserId);
        if (schoolUserOpt.isPresent()) {
            SchoolUser schoolUser = schoolUserOpt.get();
            if (!schoolUser.getSchoolId().equals(schoolId)) {
                throw new ForbiddenException(SchoolRoomMessages.SECURITY_YOU_NOT_ALLOWED_DELETE_ANOTHER);
            }
        }
    }
}