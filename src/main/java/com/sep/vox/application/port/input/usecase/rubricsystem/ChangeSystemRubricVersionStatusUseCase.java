package com.sep.vox.application.port.input.usecase.rubricsystem;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricsystem.ChangeSystemRubricVersionStatusCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.framework.Framework;
import com.sep.vox.domain.model.rubric.*;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.*;
import com.sep.vox.domain.service.rubric.RubricScoringConsistencyValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import com.sep.vox.domain.message.RubricSystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class ChangeSystemRubricVersionStatusUseCase implements IUseCase<ChangeSystemRubricVersionStatusCommand, UUID> {

    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final RubricCriterionRepository rubricCriterionRepository;
    private final FrameworkRepository frameworkRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public UUID execute(ChangeSystemRubricVersionStatusCommand command) {
        requireActiveCurrentUser();

        RubricVersion version = loadVersionToChange(command);
        Rubric rubric = loadSystemOwnedRubric(version);
        requireTransitionAllowed(command.status(), version, rubric);

        version.setStatus(command.status());

        rubricVersionRepository.save(version);
        return version.getId();
    }

    private void requireActiveCurrentUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId).orElseThrow(() -> new UnauthorizedException(RubricSystemMessages.ACCOUNT_ERROR));
        if (currentUser.getStatus() != UserStatus.ACTIVE) throw new UnauthorizedException(RubricSystemMessages.ACCOUNT_LOCKED);
    }

    private RubricVersion loadVersionToChange(ChangeSystemRubricVersionStatusCommand command) {
        RubricVersion version = rubricVersionRepository.findById(command.versionId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.RUBRIC_VERSION_NOT_FOUND));

        if (version.getStatus() == command.status()) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.VERSION_ALREADY_STATUS, String.valueOf(command.status()));
        }
        return version;
    }

    private Rubric loadSystemOwnedRubric(RubricVersion version) {
        Rubric rubric = rubricRepository.findById(version.getRubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.PARENT_RUBRIC_NOT_FOUND));
        if (rubric.getOwnerType() != RubricOwnerType.SYSTEM) {
            throw new ForbiddenException(RubricSystemMessages.ACTION_DENIED_CANNOT_CHANGE_STATUS_RUBRIC);
        }
        return rubric;
    }

    private void requireTransitionAllowed(RubricStatus targetStatus, RubricVersion version, Rubric rubric) {
        if (targetStatus == RubricStatus.PUBLISHED) {
            requirePublishable(version, rubric);
        } else if (targetStatus == RubricStatus.ARCHIVED) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.ACTION_DENIED_USE_SEPARATE_ARCHIVE_FUNCTION);
        } else if (targetStatus == RubricStatus.DRAFT) {
            // Block the loophole of moving a version back to an earlier status
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.ACTION_DENIED_PUBLISHED_ARCHIVED_VERSION_CANNOT);
        }
    }

    private void requirePublishable(RubricVersion version, Rubric rubric) {
        requireDraftWithCriteria(version);
        requireActiveFramework(rubric);

        RubricScoringConsistencyValidator.assertPublishable(
                version.getTotalScoreMethod(),
                version.getScoringScaleMin(),
                version.getScoringScaleMax(),
                rubricCriterionRepository.findByRubricVersionId(version.getId()));
    }

    private void requireDraftWithCriteria(RubricVersion version) {
        if (version.getStatus() != RubricStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.VERSION_DRAFT_STATUS_PUBLISHED_PUBLISH);
        }

        // A version without criteria or a scoring scale cannot grade anything: once published it would be
        // useless and could no longer be edited (only archived).
        if (rubricCriterionRepository.findByRubricVersionId(version.getId()).isEmpty()) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.CANNOT_PUBLISH_VERSION_BECAUSE_NO_CRITERION);
        }
    }

    private void requireActiveFramework(Rubric rubric) {
        Framework framework = frameworkRepository.findById(rubric.getFrameworkId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.LINKED_FRAMEWORK_NOT_FOUND));
        if (!framework.isActive()) {
            throw new LocalizedIllegalArgumentException(RubricSystemMessages.CANNOT_PUBLISH_RUBRIC_BECAUSE_PARENT_FRAMEWORK);
        }
    }
}
