package com.sep.vox.application.port.input.usecase.gradelevel;

import java.util.UUID;

import com.sep.vox.application.exception.DataConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.gradelevel.UpdateGradeLevelCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.GradeLevelRepository;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.message.GradeLevelMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class UpdateGradeLevelUseCase implements IUseCase<UpdateGradeLevelCommand, UUID> {

    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_DESCRIPTION_LENGTH = 2048;

    private final GradeLevelRepository gradeLevelRepository;
    private final UserContextPort userContextPort;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public UUID execute(UpdateGradeLevelCommand command) {
        requireActiveSystemAdmin();

        if (gradeLevelRepository.findById(command.gradeLevelId()).isEmpty()) {
            throw new ResourceNotFoundException(GradeLevelMessages.GRADE_LEVEL_NOT_FOUND);
        }

        String name = command.name() != null ? StringNormalization.trimAndCollapseSpaces(command.name()) : null;
        String description = command.description() != null
                ? StringNormalization.trimAndCollapseSpaces(command.description())
                : null;
        validateName(name);
        validateDescription(description);
        validateOrder(command.order());

        int updatedRows = updateAtomically(command, name, description);

        if (updatedRows == 0) {
            throw new ResourceNotFoundException(GradeLevelMessages.GRADE_LEVEL_NOT_FOUND);
        }

        return command.gradeLevelId();
    }

    private void requireActiveSystemAdmin() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        if (!userRepository.existsByIdAndStatus(currentUserId, UserStatus.ACTIVE)) {
            throw new UnauthorizedException(GradeLevelMessages.ACCOUNT_DOES_NOT_EXIST_OR_LOCKED);
        }
        if (!userContextPort.isSystemAdmin()) {
            throw new ForbiddenException(GradeLevelMessages.ONLY_SYSTEM_ADMIN_CAN_EDIT_GRADE);
        }
    }

    // Atomic update (null = keep the current value)
    private int updateAtomically(UpdateGradeLevelCommand command, String name, String description) {
        try {
            return gradeLevelRepository.updateGradeLevelAtomic(
                    command.gradeLevelId(),
                    name,
                    description,
                    command.descriptionProvided(),
                    command.order()
            );
        } catch (DataConflictException e) {
            throw new ResourceDuplicatedException(GradeLevelMessages.GRADE_LEVEL_ORDER_ALREADY_USE);
        }
    }

    private void validateName(String name) {
        if (name == null) {
            return;
        }
        if (name.isBlank()) {
            throw new LocalizedIllegalArgumentException(GradeLevelMessages.GRADE_LEVEL_NAME_MUST_NOT_EMPTY);
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new LocalizedIllegalArgumentException(GradeLevelMessages.GRADE_LEVEL_NAME_MUST_NOT_EXCEED);
        }
    }

    private void validateDescription(String description) {
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new LocalizedIllegalArgumentException(GradeLevelMessages.DESCRIPTION_MUST_NOT_EXCEED_2048_CHARACTERS);
        }
    }

    private void validateOrder(Integer order) {
        if (order != null && order <= 0) {
            throw new LocalizedIllegalArgumentException(GradeLevelMessages.GRADE_LEVEL_ORDER_MUST_GREATER_THAN);
        }
    }
}
