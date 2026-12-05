package com.sep.vox.application.port.input.usecase.scoringrule;

import com.sep.vox.domain.message.ScoringRuleMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.scoringrule.DeleteSchoolScoringRuleCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStatus;
import com.sep.vox.domain.model.scoringrule.ScoringRule;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.ScoringRuleRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class DeleteSchoolScoringRuleUseCase implements IUseCase<DeleteSchoolScoringRuleCommand, Void> {

    private final ScoringRuleRepository scoringRuleRepository;
    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public Void execute(DeleteSchoolScoringRuleCommand command) {
        requireActiveSchoolAdminOf(command.schoolId());
        ScoringRule rule = requireRuleForPolicy(command.ruleId(), command.policyId());
        AssessmentPolicy policy = requirePolicyOfSchool(rule.getPolicyId(), command.schoolId());
        requireDraftStatus(policy);

        scoringRuleRepository.deleteById(rule.getId());
        return null;
    }

    private ScoringRule requireRuleForPolicy(UUID ruleId, UUID policyId) {
        ScoringRule rule = scoringRuleRepository.findById(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException(ScoringRuleMessages.SCORING_RULE_NOT_FOUND));
        if (!rule.getPolicyId().equals(policyId)) {
            throw new ForbiddenException(ScoringRuleMessages.SECURITY_SCORING_RULE_DOES_NOT_BELONG);
        }
        return rule;
    }

    // A Scoring Rule can only be deleted while its Policy is still DRAFT (avoids silently deleting the
    // scoring rules of a PUBLISHED Policy that is grading real exams). Call it after the ownership/scope checks.
    private void requireDraftStatus(AssessmentPolicy policy) {
        if (policy.getStatus() != AssessmentPolicyStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(ScoringRuleMessages.SCORING_RULE_CAN_ONLY_DELETED_WHILE);
        }
    }

    private void requireActiveSchoolAdminOf(UUID schoolId) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(ScoringRuleMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(ScoringRuleMessages.ACCOUNT_HAS_BEEN_LOCKED);
        }

        SchoolUser schoolUser = schoolUserRepository.findByUserId(currentUserId)
                .orElseThrow(() -> new ForbiddenException(ScoringRuleMessages.YOUR_ACCOUNT_NOT_ASSIGNED_ANY_SCHOOL));
        if (!schoolUser.getSchoolId().equals(schoolId)) {
            throw new ForbiddenException(ScoringRuleMessages.SECURITY_YOU_NOT_ALLOWED_INTERFERE_ASSESSMENT);
        }

        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> new ResourceNotFoundException(ScoringRuleMessages.SCHOOL_NOT_FOUND));
        if (!school.isActive()) {
            throw new ForbiddenException(ScoringRuleMessages.ACTION_DENIED_SCHOOL_DISABLED_SYSTEM);
        }
    }

    private AssessmentPolicy requirePolicyOfSchool(UUID policyId, UUID schoolId) {
        AssessmentPolicy policy = assessmentPolicyRepository.findById(policyId)
                .orElseThrow(() -> new ResourceNotFoundException(ScoringRuleMessages.ASSESSMENT_POLICY_NOT_FOUND));
        if (policy.getSchoolId() == null || !policy.getSchoolId().equals(schoolId)) {
            throw new ForbiddenException(ScoringRuleMessages.SECURITY_YOU_NOT_ALLOWED_INTERFERE_ASSESSMENT);
        }
        return policy;
    }

}