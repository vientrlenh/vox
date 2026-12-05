package com.sep.vox.application.port.input.usecase.rubricsystem;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.mapper.rubric.RubricCriterionDtoMapper;
import com.sep.vox.application.port.input.query.rubricsystem.ViewSystemRubricCriterionDetailsQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.dto.RubricCriterionDto;
import com.sep.vox.domain.model.rubric.Rubric;
import com.sep.vox.domain.model.rubric.RubricCriterion;
import com.sep.vox.domain.model.rubric.RubricOwnerType;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.RubricCriterionRepository;
import com.sep.vox.domain.repository.RubricRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import com.sep.vox.domain.message.RubricSystemMessages;

@Service
@RequiredArgsConstructor
public class ViewSystemRubricCriterionDetailsUseCase implements IUseCase<ViewSystemRubricCriterionDetailsQuery, RubricCriterionDto> {

    private final RubricCriterionRepository rubricCriterionRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final RubricRepository rubricRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final RubricCriterionDtoMapper rubricCriterionDtoMapper;

    @Override
    @Transactional(readOnly = true)
    public RubricCriterionDto execute(ViewSystemRubricCriterionDetailsQuery query) {
        requireActiveCurrentUser();

        RubricCriterion criterion = rubricCriterionRepository.findById(query.criterionId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.CRITERION_NOT_FOUND));
        requireSystemOwnedCriterion(criterion);

        return rubricCriterionDtoMapper.toDto(criterion);
    }

    private void requireActiveCurrentUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        if (!userRepository.existsByIdAndStatus(currentUserId, UserStatus.ACTIVE)) {
            throw new UnauthorizedException(RubricSystemMessages.ACCOUNT_DOES_NOT_EXIST_LOCKED);
        }
    }

    private void requireSystemOwnedCriterion(RubricCriterion criterion) {
        RubricVersion version = rubricVersionRepository.findById(criterion.getRubricVersionId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.RUBRIC_VERSION_CONTAINING_CRITERION_NOT_FOUND));

        Rubric rubric = rubricRepository.findById(version.getRubricId())
                .orElseThrow(() -> new ResourceNotFoundException(RubricSystemMessages.PARENT_RUBRIC_NOT_FOUND));

        if (rubric.getOwnerType() != RubricOwnerType.SYSTEM) {
            throw new ForbiddenException(RubricSystemMessages.ACTION_DENIED_CRITERION_BELONGS_SCHOOL_NOT);
        }
    }
}
