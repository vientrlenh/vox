package com.sep.vox.application.port.input.usecase.scoringrule;

import com.sep.vox.domain.message.ScoringRuleMessages;

import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.scoringrule.ScoringRule;
import com.sep.vox.domain.model.user.User;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.mapper.scoringrule.ScoringRuleDtoMapper;
import com.sep.vox.application.port.input.query.scoringrule.SearchScoringRuleQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.common.PageResult;
import com.sep.vox.domain.dto.ScoringRuleDto;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.ScoringRuleRepository;
import com.sep.vox.domain.repository.UserRepository;

@Service
@RequiredArgsConstructor
public class SearchSystemScoringRuleUseCase implements IUseCase<SearchScoringRuleQuery, PageResult<ScoringRuleDto>> {

    private final ScoringRuleRepository scoringRuleRepository;
    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;
    private final ScoringRuleDtoMapper scoringRuleDtoMapper;

    @Override
    @Transactional(readOnly = true)
    public PageResult<ScoringRuleDto> execute(SearchScoringRuleQuery query) {
        requireActiveAccount();
        requireSystemPolicy(query.policyId());

        // Note: do NOT block by status here (unlike Create/Update) - the Scoring Rules may be viewed again
        // even when the Policy is already PUBLISHED/ARCHIVED, to look up the scoring history.
        PageResult<ScoringRule> pageResult = scoringRuleRepository.searchByPolicyId(
                query.policyId(), query.keyword(), query.isActive(), query.page(), query.size());

        return new PageResult<>(
                pageResult.content().stream().map(scoringRuleDtoMapper::toDto).toList(),
                pageResult.page(),
                pageResult.size(),
                pageResult.totalElements(),
                pageResult.totalPages()
        );
    }

    private void requireActiveAccount() {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(ScoringRuleMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(ScoringRuleMessages.ACCOUNT_HAS_BEEN_LOCKED);
        }
    }

    private void requireSystemPolicy(UUID policyId) {
        AssessmentPolicy policy = assessmentPolicyRepository.findById(policyId)
                .orElseThrow(() -> new ResourceNotFoundException(ScoringRuleMessages.ASSESSMENT_POLICY_NOT_FOUND));
        if (policy.getSchoolId() != null) {
            throw new ForbiddenException(ScoringRuleMessages.CANNOT_VIEW_SCORING_RULES_ASSESSMENT_POLICY);
        }
    }

}