package com.sep.vox.application.port.input.usecase.assessmentblueprint;

import com.sep.vox.domain.model.assessment.AssessmentBlueprint;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.assessmentblueprint.DeleteAssessmentBlueprintCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.repository.AssessmentBlueprintRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.message.AssessmentBlueprintMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class DeleteAssessmentBlueprintUseCase implements IUseCase<DeleteAssessmentBlueprintCommand, Void> {

    private final AssessmentBlueprintRepository assessmentBlueprintRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public Void execute(DeleteAssessmentBlueprintCommand input) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        UUID currentSchoolId = schoolUserRepository.findByUserId(currentUserId)
            .map(schoolUser -> schoolUser.getSchoolId())
            .orElseThrow(() -> new ForbiddenException(AssessmentBlueprintMessages.ACCESS_DENIED));

        AssessmentBlueprint blueprint = assessmentBlueprintRepository.findById(input.blueprintId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentBlueprintMessages.ASSESSMENT_BLUEPRINT_NOT_FOUND));
        if (!assessmentBlueprintRepository.canEditBlueprint(blueprint.getId(), currentUserId, currentSchoolId)) {
            throw new ForbiddenException(AssessmentBlueprintMessages.ACCESS_DENIED);
        }
        if (assessmentBlueprintRepository.existsUsedByAssessment(blueprint.getId())) {
            throw new LocalizedIllegalArgumentException(AssessmentBlueprintMessages.BLUEPRINT_STILL_REFERENCED_LEAST_1_ASSESSMENT);
        }

        if (blueprint.isActive()) {
            throw new LocalizedIllegalArgumentException(AssessmentBlueprintMessages.BLUEPRINT_DELETED_WHEN_ISACTIVE_FALSE);
        }

        assessmentBlueprintRepository.deleteById(blueprint.getId());
        return null;
    }
}
