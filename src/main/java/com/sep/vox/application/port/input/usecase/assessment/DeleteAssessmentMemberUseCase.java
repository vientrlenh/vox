package com.sep.vox.application.port.input.usecase.assessment;

import com.sep.vox.domain.model.assessment.Assessment;
import com.sep.vox.domain.model.assessment.AssessmentMember;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.assessment.DeleteAssessmentMemberCommand;
import com.sep.vox.application.port.input.service.AssessmentMemberManageAccessService;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.repository.AssessmentMemberRepository;
import com.sep.vox.domain.repository.AssessmentRepository;
import com.sep.vox.domain.message.AssessmentMessages;

@Service
@RequiredArgsConstructor
public class DeleteAssessmentMemberUseCase implements IUseCase<DeleteAssessmentMemberCommand, Void> {

    private final AssessmentRepository assessmentRepository;
    private final AssessmentMemberRepository assessmentMemberRepository;
    private final AssessmentMemberManageAccessService assessmentMemberManageAccessService;

    @Override
    @Transactional
    public Void execute(DeleteAssessmentMemberCommand input) {
        Assessment assessment = assessmentRepository.findById(input.assessmentId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentMessages.ASSESSMENT_NOT_FOUND));
        AssessmentMember member = assessmentMemberRepository.findById(input.memberId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentMessages.ASSESSMENT_MEMBER_NOT_FOUND));

        if (!member.getAssessmentId().equals(assessment.getId())) {
            throw new ForbiddenException(AssessmentMessages.ACCESS_DENIED);
        }

        AssessmentMemberManageAccessService.AssessmentMemberActor actor = assessmentMemberManageAccessService.requireCanManage(assessment);
        assessmentMemberManageAccessService.requireCanTouchRole(actor, member.getRole());

        assessmentMemberRepository.deleteById(member.getId());
        return null;
    }
}
