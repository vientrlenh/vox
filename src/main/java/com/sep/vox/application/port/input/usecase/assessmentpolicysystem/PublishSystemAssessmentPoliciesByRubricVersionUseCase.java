package com.sep.vox.application.port.input.usecase.assessmentpolicysystem;

import com.sep.vox.domain.message.AssessmentPolicySystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.assessmentpolicysystem.PublishSystemAssessmentPoliciesByRubricVersionCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStatus;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PublishSystemAssessmentPoliciesByRubricVersionUseCase
        implements IUseCase<PublishSystemAssessmentPoliciesByRubricVersionCommand, List<UUID>> {

    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final FrameworkVersionRepository frameworkVersionRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public List<UUID> execute(PublishSystemAssessmentPoliciesByRubricVersionCommand command) {
        requireActiveUser();
        List<AssessmentPolicy> draftPolicies = loadDraftPolicies(command);

        // Validate and publish each policy (roll everything back if one policy is invalid)
        for (AssessmentPolicy policy : draftPolicies) {
            FrameworkVersion frameworkVersion = frameworkVersionRepository.findById(policy.getFrameworkVersionId())
                    .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySystemMessages.LINKED_FRAMEWORK_VERSION_WAS_NOT_FOUND));
            if (frameworkVersion.getStatus() != FrameworkVersionStatus.PUBLISHED) {
                throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.CANNOT_PUBLISH_ASSESSMENT_POLICY_ID_BECAUSE, policy.getId());
            }

            policy.setStatus(AssessmentPolicyStatus.PUBLISHED);
        }

        return assessmentPolicyRepository.saveAll(draftPolicies)
                .stream().map(ap -> ap.getId()).toList();
    }

    private void requireActiveUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(AssessmentPolicySystemMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(AssessmentPolicySystemMessages.ACCOUNT_HAS_BEEN_LOCKED);
        }
    }

    private List<AssessmentPolicy> loadDraftPolicies(PublishSystemAssessmentPoliciesByRubricVersionCommand command) {
        RubricVersion rubricVersion = rubricVersionRepository.findById(command.rubricVersionId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySystemMessages.RUBRIC_VERSION_NOT_FOUND));
        if (rubricVersion.getStatus() != RubricStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.ASSESSMENT_POLICIES_CAN_ONLY_PUBLISHED_BULK);
        }

        List<AssessmentPolicy> draftPolicies = assessmentPolicyRepository
                .findDraftSystemWideByRubricVersionId(command.rubricVersionId());
        if (draftPolicies.isEmpty()) {
            throw new ResourceNotFoundException(AssessmentPolicySystemMessages.NO_DRAFT_SYSTEM_ASSESSMENT_POLICY_LINKED);
        }
        return draftPolicies;
    }
}
