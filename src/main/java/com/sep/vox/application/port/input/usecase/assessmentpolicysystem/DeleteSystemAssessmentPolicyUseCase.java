package com.sep.vox.application.port.input.usecase.assessmentpolicysystem;

import com.sep.vox.domain.message.AssessmentPolicySystemMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.command.assessmentpolicysystem.DeleteSystemAssessmentPolicyCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicy;
import com.sep.vox.domain.model.assessmentpolicy.AssessmentPolicyStatus;
import com.sep.vox.domain.model.user.User;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.domain.repository.AssessmentPolicyRepository;
import com.sep.vox.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DeleteSystemAssessmentPolicyUseCase implements IUseCase<DeleteSystemAssessmentPolicyCommand, Void> {

    private final AssessmentPolicyRepository assessmentPolicyRepository;
    private final UserRepository userRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public Void execute(DeleteSystemAssessmentPolicyCommand command) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(() -> new UnauthorizedException(AssessmentPolicySystemMessages.ACCOUNT_NOT_FOUND));
        if (currentUser.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException(AssessmentPolicySystemMessages.ACCOUNT_HAS_BEEN_LOCKED);
        }

        AssessmentPolicy policy = assessmentPolicyRepository.findById(command.policyId())
                .orElseThrow(() -> new ResourceNotFoundException(AssessmentPolicySystemMessages.ASSESSMENT_POLICY_NOT_FOUND));
        if (policy.getSchoolId() != null) {
            throw new ForbiddenException(AssessmentPolicySystemMessages.SCHOOLS_ASSESSMENT_POLICY_CANNOT_MODIFIED_HERE);
        }

        if (policy.getStatus() != AssessmentPolicyStatus.DRAFT) {
            throw new LocalizedIllegalArgumentException(AssessmentPolicySystemMessages.ONLY_ASSESSMENT_POLICY_DRAFT_STATUS_CAN);
        }
        assessmentPolicyRepository.deleteById(policy.getId());
        return null;
    }
}
