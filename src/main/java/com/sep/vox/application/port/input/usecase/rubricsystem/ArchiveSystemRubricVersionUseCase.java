package com.sep.vox.application.port.input.usecase.rubricsystem;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricsystem.ArchiveSystemRubricVersionCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;
import com.sep.vox.domain.message.RubricSystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class ArchiveSystemRubricVersionUseCase implements IUseCase<ArchiveSystemRubricVersionCommand, UUID> {

    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final AssessmentPolicyRepository assessmentPolicyRepository;

    @Override
    @Transactional
    public UUID execute(ArchiveSystemRubricVersionCommand command) {
        requireActiveCurrentUser();
        RubricVersion version = loadSystemOwnedVersion(command.versionId());
        requireArchivable(version);

        Instant now = Instant.now();
        version.setStatus(RubricStatus.ARCHIVED);
        // effectiveTo must not move before effectiveFrom when the version has not reached its effective date yet.
        version.setEffectiveTo(now.isBefore(version.getEffectiveFrom()) ? version.getEffectiveFrom() : now);

        RubricVersion saved = rubricVersionRepository.save(version);
        return saved.getId();
    }

    private void requireActiveCurrentUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(RubricSystemMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(RubricSystemMessages.ACCOUNT_BEEN_LOCKED);
        }
    }

    private RubricVersion loadSystemOwnedVersion(UUID versionId) {
        RubricVersion version = rubricVersionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.RUBRIC_VERSION_NOT_FOUND_2));

        Rubric rubric = rubricRepository.findById(version.getRubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.PARENT_RUBRIC_NOT_FOUND));
        if (rubric.getOwnerType() != RubricOwnerType.SYSTEM) {
            throw new ForbiddenException(RubricSystemMessages.ACTION_DENIED_CANNOT_INTERFERE_VERSION_SCHOOL);
        }
        return version;
    }

    private void requireArchivable(RubricVersion version) {
        if (version.getStatus() != RubricStatus.PUBLISHED) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.VERSION_PUBLISHED_STATUS_ARCHIVED_ARCHIVE);
        }

        // Archiving unconditionally would leave an active Policy pointing at an ARCHIVED version. Symmetric
        // with existsOtherActiveByRubricVersionId on the Policy archive side (ArchiveSystemAssessmentPolicyUseCase).
        if (assessmentPolicyRepository.existsActiveByRubricVersionId(version.getId())) {
            throw new LocalizedIllegalArgumentException(
                    RubricSystemMessages.CANNOT_ARCHIVE_VERSION_BECAUSE_DRAFT_PUBLISHED);
        }
    }
}
