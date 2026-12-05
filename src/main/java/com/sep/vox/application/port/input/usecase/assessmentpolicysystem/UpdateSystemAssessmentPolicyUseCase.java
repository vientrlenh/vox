package com.sep.vox.application.port.input.usecase.assessmentpolicysystem;

import com.sep.vox.domain.message.AssessmentPolicySystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.assessmentpolicysystem.UpdateAssessmentPolicyCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStatus;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStrictness;
import com.sep.vox.domain.model.framework.FrameworkResultBand;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UpdateSystemAssessmentPolicyUseCase implements IUseCase<UpdateAssessmentPolicyCommand, UUID> {

    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final FrameworkResultBandRepository frameworkResultBandRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public UUID execute(UpdateAssessmentPolicyCommand command) {
        requireActiveUser();
        AssessmentPolicy policy = loadSystemPolicy(command);

        if (policy.getStatus() != AssessmentPolicyStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.ASSESSMENT_POLICY_CAN_ONLY_UPDATED_WHILE);
        }

        requireTargetBandOfPolicyFramework(command, policy);
        Instant effectiveTo = effectiveToAfterValidation(command, policy);
        applyChanges(policy, command, effectiveTo);

        AssessmentPolicy saved = assessmentPolicyRepository.save(policy);
        return saved.getId();
    }

    private void requireActiveUser() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(AssessmentPolicySystemMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(AssessmentPolicySystemMessages.ACCOUNT_HAS_BEEN_LOCKED);
        }
    }

    private AssessmentPolicy loadSystemPolicy(UpdateAssessmentPolicyCommand command) {
        AssessmentPolicy policy = assessmentPolicyRepository.findById(command.policyId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySystemMessages.ASSESSMENT_POLICY_NOT_FOUND));

        if (policy.getSchoolId() != null) {
            throw new ForbiddenException(AssessmentPolicySystemMessages.ACTION_DENIED_SCHOOLS_ASSESSMENT_POLICY_CANNOT);
        }
        return policy;
    }

    private void requireTargetBandOfPolicyFramework(UpdateAssessmentPolicyCommand command, AssessmentPolicy policy) {
        // frameworkVersionId stays the same and cannot be changed
        FrameworkResultBand targetBand = frameworkResultBandRepository.findById(command.targetFrameworkBandId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySystemMessages.TARGET_BAND_TARGETFRAMEWORKBANDID_NOT_FOUND));
        if (!targetBand.getFrameworkVersionId().equals(policy.getFrameworkVersionId())) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.TARGET_BAND_MUST_BELONG_FRAMEWORK_VERSION);
        }
    }

    /** Validates the effective period against the end date that will be stored (omitted keeps the stored one). */
    private Instant effectiveToAfterValidation(UpdateAssessmentPolicyCommand command, AssessmentPolicy policy) {
        if (command.effectiveFrom() == null) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.EFFECTIVE_START_DATE_EFFECTIVEFROM_MUST_NOT);
        }
        Instant effectiveTo = command.effectiveToProvided() ? command.effectiveTo() : policy.getEffectiveTo();
        if (effectiveTo != null && command.effectiveFrom().isAfter(effectiveTo)) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.EFFECTIVE_START_DATE_MUST_NOT_AFTER);
        }
        return effectiveTo;
    }

    /**
     * Updates the business fields (frameworkVersionId/rubricVersionId/languageId/scope do not change).
     * An omitted passingScore/strictness keeps the stored value; an explicit null clears passingScore and stores STANDARD.
     */
    private void applyChanges(AssessmentPolicy policy, UpdateAssessmentPolicyCommand command, Instant effectiveTo) {
        policy.setTargetFrameworkBandId(command.targetFrameworkBandId());
        if (command.passingScoreProvided()) {
            policy.setPassingScore(command.passingScore());
        }
        if (command.strictnessProvided()) {
            policy.setStrictness(command.strictness() != null ? command.strictness() : AssessmentPolicyStrictness.STANDARD);
        }
        policy.setEffectiveFrom(command.effectiveFrom());
        policy.setEffectiveTo(effectiveTo);
    }
}
