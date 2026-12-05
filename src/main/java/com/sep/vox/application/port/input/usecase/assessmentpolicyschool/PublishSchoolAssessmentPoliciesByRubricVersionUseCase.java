package com.sep.vox.application.port.input.usecase.assessmentpolicyschool;

import com.sep.vox.domain.message.AssessmentPolicySchoolMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.assessmentpolicyschool.PublishSchoolAssessmentPoliciesByRubricVersionCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStatus;
import com.sep.vox.domain.model.framework.FrameworkVersion;
import com.sep.vox.domain.model.framework.FrameworkVersionStatus;
import com.sep.vox.domain.model.rubric.RubricStatus;
import com.sep.vox.domain.model.rubric.RubricVersion;
import com.sep.vox.domain.model.school.School;
import com.sep.vox.domain.model.school.SchoolUser;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.FrameworkVersionRepository;
import com.sep.vox.domain.repository.RubricVersionRepository;
import com.sep.vox.domain.repository.SchoolRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PublishSchoolAssessmentPoliciesByRubricVersionUseCase
        implements IUseCase<PublishSchoolAssessmentPoliciesByRubricVersionCommand, List<UUID>> {

    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final FrameworkVersionRepository frameworkVersionRepository;
    private final RubricVersionRepository rubricVersionRepository;
    private final SchoolRepository schoolRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public List<UUID> execute(PublishSchoolAssessmentPoliciesByRubricVersionCommand command) {
        requireActiveSchoolAdmin(command.schoolId());
        List<AssessmentPolicy> draftPolicies = loadDraftPolicies(command);

        // Validate and publish each policy (roll everything back if one policy is invalid)
        for (AssessmentPolicy policy : draftPolicies) {
            FrameworkVersion frameworkVersion = frameworkVersionRepository.findById(policy.getFrameworkVersionId())
                    .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySchoolMessages.LINKED_FRAMEWORK_VERSION_WAS_NOT_FOUND));
            if (frameworkVersion.getStatus() != FrameworkVersionStatus.PUBLISHED) {
                throw new LocalizedIllegalArgumentException(AssessmentPolicySchoolMessages.CANNOT_PUBLISH_ASSESSMENT_POLICY_ID_BECAUSE, policy.getId());
            }

            policy.setStatus(AssessmentPolicyStatus.PUBLISHED);
        }

        return assessmentPolicyRepository.saveAll(draftPolicies)
                .stream().map(ap -> ap.getId()).toList();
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

    private List<AssessmentPolicy> loadDraftPolicies(PublishSchoolAssessmentPoliciesByRubricVersionCommand command) {
        RubricVersion rubricVersion = rubricVersionRepository.findById(command.rubricVersionId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySchoolMessages.RUBRIC_VERSION_NOT_FOUND));
        if (rubricVersion.getStatus() != RubricStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySchoolMessages.ASSESSMENT_POLICIES_CAN_ONLY_PUBLISHED_BULK);
        }

        List<AssessmentPolicy> draftPolicies = assessmentPolicyRepository
                .findDraftBySchoolIdAndRubricVersionId(command.schoolId(), command.rubricVersionId());
        if (draftPolicies.isEmpty()) {
            throw new ResourceNotFoundException(AssessmentPolicySchoolMessages.NO_DRAFT_ASSESSMENT_POLICY_SCHOOL_LINKED);
        }
        return draftPolicies;
    }
}
