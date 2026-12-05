package com.sep.vox.application.port.input.usecase.assessmentpolicyschool;

import com.sep.vox.domain.message.AssessmentPolicySchoolMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.assessmentpolicysystem.UpdateAssessmentPolicyCommand;
import com.sep.vox.application.port.input.service.GradeLevelBandScopeGuardService;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStatus;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStrictness;
import com.sep.vox.domain.model.framework.FrameworkResultBand;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UpdateSchoolAssessmentPolicyUseCase implements IUseCase<UpdateAssessmentPolicyCommand, UUID> {

    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final FrameworkResultBandRepository frameworkResultBandRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final GradeLevelBandScopeGuardService gradeLevelBandScopeGuardService;

    @Override
    @Transactional
    public UUID execute(UpdateAssessmentPolicyCommand command) {
        requireActiveSchoolAdmin(command.schoolId());
        AssessmentPolicy policy = loadPolicyOfSchool(command);

        if (policy.getStatus() != AssessmentPolicyStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySchoolMessages.ASSESSMENT_POLICY_CAN_ONLY_UPDATED_WHILE);
        }

        requireTargetBandWithinScope(command, policy);
        Instant effectiveTo = effectiveToAfterValidation(command, policy);
        applyChanges(policy, command, effectiveTo);

        AssessmentPolicy saved = assessmentPolicyRepository.save(policy);
        return saved.getId();
    }

    private void requireActiveSchoolAdmin(UUID schoolId) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(AssessmentPolicySchoolMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(AssessmentPolicySchoolMessages.ACCOUNT_HAS_BEEN_LOCKED);
        }

        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new ForbiddenException(AssessmentPolicySchoolMessages.YOUR_ACCOUNT_NOT_ASSIGNED_ANY_SCHOOL));
        if (!schoolUser.getSchoolId().equals(schoolId)) {
            throw new ForbiddenException(AssessmentPolicySchoolMessages.SECURITY_YOU_NOT_ALLOWED_MODIFY_ASSESSMENT);
        }

        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySchoolMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) {
            throw new ForbiddenException(AssessmentPolicySchoolMessages.ACTION_DENIED_SCHOOL_HAS_BEEN_DEACTIVATED);
        }
    }

    private AssessmentPolicy loadPolicyOfSchool(UpdateAssessmentPolicyCommand command) {
        AssessmentPolicy policy = assessmentPolicyRepository.findById(command.policyId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySchoolMessages.ASSESSMENT_POLICY_NOT_FOUND));
        if (policy.getSchoolId() == null || !policy.getSchoolId().equals(command.schoolId())) {
            throw new ForbiddenException(AssessmentPolicySchoolMessages.SECURITY_YOU_NOT_ALLOWED_MODIFY_ASSESSMENT);
        }
        return policy;
    }

    private void requireTargetBandWithinScope(UpdateAssessmentPolicyCommand command, AssessmentPolicy policy) {
        // frameworkVersionId stays the same and cannot be changed
        FrameworkResultBand targetBand = frameworkResultBandRepository.findById(command.targetFrameworkBandId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySchoolMessages.TARGET_BAND_TARGETFRAMEWORKBANDID_NOT_FOUND));
        if (!targetBand.getFrameworkVersionId().equals(policy.getFrameworkVersionId())) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySchoolMessages.TARGET_BAND_MUST_BELONG_FRAMEWORK_VERSION);
        }

        // Band ceiling per grade level. The scope cannot be edited here, so it is taken straight from the existing policy --
        // but the Band CAN be edited, so without this check a policy created within the ceiling would still be
        // pushed past the ceiling right afterwards.
        gradeLevelBandScopeGuardService.assertWithinScope(
                policy.getGradeLevelId(), policy.getSchoolGradeId(), policy.getSchoolClassId(),
                policy.getFrameworkVersionId(), targetBand);
    }

    /** Validates the effective period against the end date that will be stored (omitted keeps the stored one). */
    private Instant effectiveToAfterValidation(UpdateAssessmentPolicyCommand command, AssessmentPolicy policy) {
        if (command.effectiveFrom() == null) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySchoolMessages.EFFECTIVE_START_DATE_EFFECTIVEFROM_MUST_NOT);
        }
        Instant effectiveTo = command.effectiveToProvided() ? command.effectiveTo() : policy.getEffectiveTo();
        if (effectiveTo != null && command.effectiveFrom().isAfter(effectiveTo)) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySchoolMessages.EFFECTIVE_START_DATE_MUST_NOT_AFTER);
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
