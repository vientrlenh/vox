package com.sep.vox.application.port.input.usecase.assessment;

import com.sep.vox.domain.model.assessment.Assessment;
import java.time.Instant;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.assessment.CreateAssessmentMemberCommand;
import com.sep.vox.application.port.input.service.AssessmentMemberManageAccessService;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.dto.AssessmentMemberDto;
import com.sep.vox.domain.mapper.AssessmentMemberDtoMapper;
import com.sep.vox.domain.model.assessment.AssessmentMember;
import com.sep.vox.domain.model.assessment.AssessmentMemberRole;
import com.sep.vox.domain.repository.AssessmentMemberRepository;
import com.sep.vox.domain.repository.AssessmentRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;
import com.sep.vox.domain.message.AssessmentMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

@Service
@RequiredArgsConstructor
public class CreateAssessmentMemberUseCase implements IUseCase<CreateAssessmentMemberCommand, AssessmentMemberDto> {

    private final AssessmentRepository assessmentRepository;
    private final AssessmentMemberRepository assessmentMemberRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final AssessmentMemberManageAccessService assessmentMemberManageAccessService;

    @Override
    @Transactional
    public AssessmentMemberDto execute(CreateAssessmentMemberCommand input) {
        Assessment assessment = assessmentRepository.findById(input.assessmentId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentMessages.ASSESSMENT_NOT_FOUND));

        AssessmentMemberManageAccessService.AssessmentMemberActor actor = assessmentMemberManageAccessService.requireCanManage(assessment);
        AssessmentMemberRole role = input.role();
        assessmentMemberManageAccessService.requireCanTouchRole(actor, role);

        if (!schoolUserRepository.existsBySchoolIdAndUserId(assessment.getSchoolId(), input.userId())) {
            throw new LocalizedIllegalArgumentException(AssessmentMessages.USER_DOES_NOT_BELONG_SCHOOL_ASSESSMENT);
        }
        if (assessmentMemberRepository.existsByAssessmentIdAndUserIdAndRole(assessment.getId(), input.userId(), role)) {
            throw new LocalizedIllegalArgumentException(AssessmentMessages.USER_ALREADY_ROLE_ASSESSMENT);
        }

        AssessmentMember member = AssessmentMember.granted(
                assessment.getId(), input.userId(), role, Instant.now(), actor.userId());
        return AssessmentMemberDtoMapper.toDto(assessmentMemberRepository.save(member));
    }
}
