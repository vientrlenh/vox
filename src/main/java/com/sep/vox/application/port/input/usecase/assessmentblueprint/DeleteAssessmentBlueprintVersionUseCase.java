package com.sep.vox.application.port.input.usecase.assessmentblueprint;

import com.sep.vox.domain.model.assessment.AssessmentBlueprintSection;
import com.sep.vox.domain.model.assessment.AssessmentBlueprintSlot;
import com.sep.vox.domain.model.assessment.AssessmentBlueprintVersion;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.port.input.command.assessmentblueprint.DeleteAssessmentBlueprintVersionCommand;
import com.sep.vox.application.port.input.service.AssessmentBlueprintEditAccessService;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.assessment.AssessmentBlueprintVersionStatus;
import com.sep.vox.domain.repository.AssessmentBlueprintSectionRepository;
import com.sep.vox.domain.repository.AssessmentBlueprintSlotRepository;
import com.sep.vox.domain.repository.AssessmentBlueprintVersionRepository;
import com.sep.vox.domain.message.AssessmentBlueprintMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class DeleteAssessmentBlueprintVersionUseCase implements IUseCase<DeleteAssessmentBlueprintVersionCommand, Void> {

    private final AssessmentBlueprintVersionRepository assessmentBlueprintVersionRepository;
    private final AssessmentBlueprintSectionRepository assessmentBlueprintSectionRepository;
    private final AssessmentBlueprintSlotRepository assessmentBlueprintSlotRepository;
    private final AssessmentBlueprintEditAccessService assessmentBlueprintEditAccessService;

    @Override
    @Transactional
    public Void execute(DeleteAssessmentBlueprintVersionCommand input) {
        AssessmentBlueprintVersion version =
            assessmentBlueprintEditAccessService.requireEditableVersion(input.versionId()).version();
        if (version.getStatus() != AssessmentBlueprintVersionStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(AssessmentBlueprintMessages.VERSION_DELETED_DRAFT);
        }
        if (assessmentBlueprintVersionRepository.existsUsedByVersion(version.getId())) {
            throw new LocalizedIllegalArgumentException(AssessmentBlueprintMessages.VERSION_STILL_REFERENCED_LEAST_1_ASSESSMENT);
        }

        deleteSectionsWithSlots(version);
        assessmentBlueprintVersionRepository.deleteById(version.getId());
        return null;
    }

    private void deleteSectionsWithSlots(AssessmentBlueprintVersion version) {
        for (AssessmentBlueprintSection section : assessmentBlueprintSectionRepository.findByBlueprintVersionId(version.getId())) {
            for (AssessmentBlueprintSlot slot : assessmentBlueprintSlotRepository.findBySectionId(section.getId())) {
                assessmentBlueprintSlotRepository.deleteById(slot.getId());
            }
            assessmentBlueprintSectionRepository.deleteById(section.getId());
        }
    }
}
