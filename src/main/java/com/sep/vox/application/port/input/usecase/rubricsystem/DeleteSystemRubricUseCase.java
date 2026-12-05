package com.sep.vox.application.port.input.usecase.rubricsystem;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricsystem.DeleteSystemRubricCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.RubricCriterionRepository;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.RubricResultBandRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import com.sep.vox.domain.message.RubricSystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class DeleteSystemRubricUseCase implements IUseCase<DeleteSystemRubricCommand, Void> {

    private final RubricRepository rubricRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final RubricCriterionRepository rubricCriterionRepository; // Added
    private final RubricResultBandRepository rubricResultBandRepository; // Added
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public Void execute(DeleteSystemRubricCommand command) {
        requireActiveCurrentUser();
        Rubric rubric = loadSystemOwnedRubric(command.rubricId());

        List<RubricVersion> versions = rubricVersionRepository.findByRubricId(rubric.getId());
        requireAllVersionsDraft(versions);

        // Every version is DRAFT (never used), so deleting the whole tree is safe.
        deleteVersionsWithChildren(versions);

        rubricRepository.deleteById(rubric.getId());

        return null;
    }

    private void requireActiveCurrentUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(RubricSystemMessages.ACCOUNT_NOT_FOUND));

        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(RubricSystemMessages.YOUR_ACCOUNT_BEEN_LOCKED);
        }
    }

    private Rubric loadSystemOwnedRubric(UUID rubricId) {
        Rubric rubric = rubricRepository.findById(rubricId)
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.SYSTEM_RUBRIC_NOT_FOUND));

        // Hard rule: a System Admin must never delete a school's rubric.
        if (rubric.getOwnerType() != RubricOwnerType.SYSTEM) {
            throw new ForbiddenException(RubricSystemMessages.ACTION_DENIED_SYSTEM_ADMIN_CANNOT_INTERFERE);
        }
        return rubric;
    }

    private void requireAllVersionsDraft(List<RubricVersion> versions) {
        boolean hasLockedVersion = versions.stream()
                .anyMatch(v -> v.getStatus() != RubricStatus.DRAFT);

        if (hasLockedVersion) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.CANNOT_DELETE_RUBRIC_BECAUSE_CONTAINS_PUBLISHED);
        }
    }

    private void deleteVersionsWithChildren(List<RubricVersion> versions) {
        if (!versions.isEmpty()) {
            for (RubricVersion version : versions) {
                rubricCriterionRepository.deleteByRubricVersionId(version.getId());
                rubricResultBandRepository.deleteByRubricVersionId(version.getId());
                rubricVersionRepository.deleteById(version.getId());
            }
        }
    }
}
