package com.sep.vox.application.port.input.usecase.framework;

import com.sep.vox.domain.model.framework.FrameworkCriterion;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.framework.DeleteFrameworkVersionCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.FrameworkCriterionBandRepository;
import com.sep.vox.domain.repository.FrameworkCriterionRepository;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.message.FrameworkMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class DeleteFrameworkVersionUseCase implements IUseCase<DeleteFrameworkVersionCommand, Void> {

    private final FrameworkVersionRepository frameworkVersionRepository;
    private final FrameworkCriterionRepository frameworkCriterionRepository;
    private final FrameworkCriterionBandRepository frameworkCriterionBandRepository;
    private final FrameworkResultBandRepository frameworkResultBandRepository;
    private final AssessmentPolicyRepository assessmentPolicyRepository;

    @Override
    @Transactional
    public Void execute(DeleteFrameworkVersionCommand input) {
        FrameworkVersion version = frameworkVersionRepository.findByIdForUpdate(input.versionId())
            .orElseThrow(() -> new ResourceNotFoundException(FrameworkMessages.FRAMEWORK_VERSION_NOT_FOUND));

        if (!version.getFrameworkId().equals(input.frameworkId())) {
            throw new LocalizedIllegalArgumentException(FrameworkMessages.VERSION_DOES_NOT_BELONG_FRAMEWORK);
        }

        if (version.getStatus() == FrameworkVersionStatus.DRAFT) {
            deleteVersionAndChildren(input.versionId());
        } else {
            if (assessmentPolicyRepository.existsByFrameworkVersionId(input.versionId())) {
                throw new LocalizedIllegalArgumentException(FrameworkMessages.CANNOT_ARCHIVE_FRAMEWORK_VERSION_POLICY_USING);
            }
            frameworkVersionRepository.updateStatus(input.versionId(), FrameworkVersionStatus.ARCHIVED);
        }

        return null;
    }

    private void deleteVersionAndChildren(java.util.UUID versionId) {
        List<FrameworkCriterion> criteria = frameworkCriterionRepository.findByFrameworkVersionId(versionId);
        if (!criteria.isEmpty()) {
            frameworkCriterionBandRepository.deleteByFrameworkCriterionIdIn(
                criteria.stream().map(c -> c.getId()).toList());
        }
        frameworkCriterionRepository.deleteByFrameworkVersionId(versionId);
        frameworkResultBandRepository.deleteByFrameworkVersionId(versionId);
        frameworkVersionRepository.deleteById(versionId);
    }
}
