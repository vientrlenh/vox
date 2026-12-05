package com.sep.vox.application.port.input.usecase.rubricsystem;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.rubricsystem.DeleteSystemRubricResultBandCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.rubric.*;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import com.sep.vox.domain.message.RubricSystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class DeleteSystemRubricResultBandUseCase implements IUseCase<DeleteSystemRubricResultBandCommand, Void> {

    private final RubricResultBandRepository rubricResultBandRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public Void execute(DeleteSystemRubricResultBandCommand command) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId).orElseThrow(() -> new UnauthorizedException(RubricSystemMessages.ACCOUNT_ERROR));
        if (currentUser.getStatus() != UserStatus.ACTIVE) throw new UnauthorizedException(RubricSystemMessages.ACCOUNT_LOCKED);

        RubricVersion version = rubricVersionRepository.findById(command.versionId()).orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.VERSION_NOT_FOUND));
        if (version.getStatus() != RubricStatus.DRAFT) throw new LocalizedIllegalArgumentException(RubricSystemMessages.DELETED_WHILE_DRAFT);

        Rubric rubric = rubricRepository.findById(version.getRubricId()).orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.RUBRIC_NOT_FOUND));
        if (rubric.getOwnerType() != RubricOwnerType.SYSTEM) throw new ForbiddenException(RubricSystemMessages.CANNOT_DELETE_DATA_SCHOOL);

        RubricResultBand resultBand = rubricResultBandRepository.findById(command.resultBandId()).orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.RESULT_BAND_NOT_FOUND));
        if (!resultBand.getRubricVersionId().equals(version.getId())) throw new LocalizedIllegalArgumentException(RubricSystemMessages.RESULT_BAND_BELONGS_DIFFERENT_VERSION);

        rubricResultBandRepository.deleteById(resultBand.getId());

        return null;
    }
}