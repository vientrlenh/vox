package com.sep.vox.application.port.input.usecase.scoringrule;

import com.sep.vox.domain.message.ScoringRuleMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

import com.sep.vox.domain.model.user.User;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.mapper.scoringrule.ScoringRuleParamsMapper;
import com.sep.vox.application.port.input.command.scoringrule.CreateScoringRuleCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStatus;
import com.sep.vox.domain.model.framework.FrameworkResultBand;
import com.sep.vox.domain.model.rubric.RubricCriterion;
import com.sep.vox.domain.model.scoringrule.ScoringRule;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.FrameworkResultBandRepository;
import com.sep.vox.domain.repository.RubricCriterionRepository;
import com.sep.vox.domain.repository.ScoringRuleRepository;
import com.sep.vox.domain.repository.UserRepository;
import com.sep.vox.domain.valueobject.scoringruleaction.CapCriterionScoreParams;
import com.sep.vox.domain.valueobject.scoringruleaction.CapFrameworkResultBandParams;
import com.sep.vox.domain.valueobject.scoringruleaction.CriterionScoreDeltaParams;
import com.sep.vox.domain.valueobject.scoringruleaction.ScoringRuleActionParams;
import com.sep.vox.domain.valueobject.scoringruleaction.SetFrameworkResultBandParams;
import com.sep.vox.domain.valueobject.scoringrulecondition.CriterionScoreThresholdParams;
import com.sep.vox.domain.valueobject.scoringrulecondition.ScoringRuleConditionParams;

@Service
@RequiredArgsConstructor
public class CreateSystemScoringRuleUseCase implements IUseCase<CreateScoringRuleCommand, UUID> {

    private final ScoringRuleRepository scoringRuleRepository;
    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final RubricCriterionRepository rubricCriterionRepository;
    private final FrameworkResultBandRepository frameworkResultBandRepository;
    private final ScoringRuleParamsMapper scoringRuleParamsMapper;

    @Override
    @Transactional
    public UUID execute(CreateScoringRuleCommand command) {
        requireActiveAccount();
        AssessmentPolicy policy = requireSystemPolicy(command.policyId());
        requireDraftPolicy(policy);

        String safeCode = command.code().strip();
        requireCodeUnused(command.policyId(), safeCode);
        requirePositivePriority(command.priority());

        // Convert the raw JSON Map -> the concrete Value Object matching the chosen conditionType/actionType
        // (if the params do not match the expected structure, ScoringRuleParamsMapper throws IllegalArgumentException)
        ScoringRuleConditionParams conditionParams = scoringRuleParamsMapper.toConditionParams(command.conditionType(), command.conditionParams());
        ScoringRuleActionParams actionParams = scoringRuleParamsMapper.toActionParams(command.actionType(), command.actionParams());

        // Check that criterionCode/bandCode (if present) really exist in the Policy's Rubric Version
        validateCriterionReferences(policy.getRubricVersionId(), policy.getFrameworkVersionId(), conditionParams, actionParams);

        return scoringRuleRepository.save(toNewRule(command, safeCode, conditionParams, actionParams)).getId();
    }

    // Checks that the criterionCode/bandCode values (given as codes, not UUIDs) in the ScoringRule's conditionParams/actionParams
    // really exist in the Rubric Version of the Assessment Policy, and that frameworkResultBandId (if present)
    // really exists and belongs to the Framework Version of the Policy.
    private void validateCriterionReferences(UUID rubricVersionId, UUID frameworkVersionId,
            ScoringRuleConditionParams conditionParams, ScoringRuleActionParams actionParams) {
        switch (conditionParams) {
            case CriterionScoreThresholdParams p -> requireCriterion(rubricVersionId, p.criterionCode());
            default -> {
            }
        }

        switch (actionParams) {
            case CapCriterionScoreParams p -> requireCriterion(rubricVersionId, p.criterionCode());
            case CriterionScoreDeltaParams p -> requireCriterion(rubricVersionId, p.criterionCode());
            case SetFrameworkResultBandParams p -> requireFrameworkResultBand(frameworkVersionId, p.frameworkResultBandId());
            case CapFrameworkResultBandParams p -> requireFrameworkResultBand(frameworkVersionId, p.maxResultBandId());
            default -> {
            }
        }
    }

    private RubricCriterion requireCriterion(UUID rubricVersionId, String criterionCode) {
        return rubricCriterionRepository.findByRubricVersionIdAndCode(rubricVersionId, criterionCode)
                .orElseThrow(() -> new ResourceNotFoundException(ScoringRuleMessages.CRITERION_CODE_CRITERIONCODE_DOES_NOT_EXIST, criterionCode));
    }

    private void requireFrameworkResultBand(UUID frameworkVersionId, UUID frameworkResultBandId) {
        FrameworkResultBand band = frameworkResultBandRepository.findById(frameworkResultBandId)
                .orElseThrow(() -> new ResourceNotFoundException(ScoringRuleMessages.FRAMEWORK_RESULT_BAND_NOT_FOUND_ID, frameworkResultBandId));
        if (!band.getFrameworkVersionId().equals(frameworkVersionId)) {
            throw new ResourceNotFoundException(ScoringRuleMessages.FRAMEWORK_RESULT_BAND_DOES_NOT_BELONG, frameworkResultBandId);
        }
    }

    private void requireActiveAccount() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(ScoringRuleMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(ScoringRuleMessages.ACCOUNT_HAS_BEEN_LOCKED);
        }
    }

    private AssessmentPolicy requireSystemPolicy(UUID policyId) {
        AssessmentPolicy policy = assessmentPolicyRepository.findById(policyId)
                .orElseThrow(() -> new ResourceNotFoundException(ScoringRuleMessages.ASSESSMENT_POLICY_NOT_FOUND));
        if (policy.getSchoolId() != null) {
            throw new ForbiddenException(ScoringRuleMessages.CANNOT_INTERFERE_ASSESSMENT_POLICY_SCHOOL);
        }
        return policy;
    }

    private void requireDraftPolicy(AssessmentPolicy policy) {
        // A Scoring Rule can only be added while the Policy is still DRAFT. Reason: a PUBLISHED Policy is
        // already grading real exams; adding a rule silently midway would make exams of the same Policy
        // be graded inconsistently (before/after the rule was added) with nobody able to control it.
        if (policy.getStatus() != AssessmentPolicyStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(ScoringRuleMessages.SCORING_RULE_CAN_ONLY_ADDED_WHILE);
        }
    }

    private void requireCodeUnused(UUID policyId, String safeCode) {
        if (scoringRuleRepository.existsByPolicyIdAndCode(policyId, safeCode)) {
            throw new LocalizedIllegalArgumentException(ScoringRuleMessages.SCORING_RULE_CODE_ALREADY_EXISTS_ASSESSMENT, safeCode);
        }
    }

    private void requirePositivePriority(int priority) {
        if (priority <= 0) {
            throw new LocalizedIllegalArgumentException(ScoringRuleMessages.PRIORITY_MUST_GREATER_THAN_0);
        }
    }

    private ScoringRule toNewRule(CreateScoringRuleCommand command, String safeCode,
            ScoringRuleConditionParams conditionParams, ScoringRuleActionParams actionParams) {
        return ScoringRule.forPolicy(
            command.policyId(),
            safeCode,
            command.name().strip(),
            command.description(),
            command.conditionType(),
            conditionParams,
            command.actionType(),
            actionParams,
            command.priority(),
            command.severity(),
            command.stopProcessing(),
            command.isActive());
    }

}