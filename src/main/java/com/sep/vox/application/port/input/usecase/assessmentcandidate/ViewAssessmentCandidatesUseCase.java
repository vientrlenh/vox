package com.sep.vox.application.port.input.usecase.assessmentcandidate;

import com.sep.vox.domain.message.AssessmentCandidateMessages;
import com.sep.vox.domain.model.assessment.AssessmentCandidate;
import java.util.List;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.query.assessmentcandidate.ViewAssessmentCandidatesQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.application.query.repository.UserRoleQueryRepository;
import com.sep.vox.domain.dto.AssessmentCandidateDto;
import com.sep.vox.domain.mapper.AssessmentCandidateDtoMapper;
import com.sep.vox.domain.model.assessment.Assessment;
import com.sep.vox.domain.model.assessment.AssessmentMemberRole;
import com.sep.vox.domain.repository.AssessmentCandidateRepository;
import com.sep.vox.domain.repository.AssessmentMemberRepository;
import com.sep.vox.domain.repository.AssessmentRepository;
import com.sep.vox.domain.repository.AssessmentScheduleProctorRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;

@Service
@RequiredArgsConstructor
public class ViewAssessmentCandidatesUseCase implements IUseCase<ViewAssessmentCandidatesQuery, List<AssessmentCandidateDto>> {

    private final AssessmentRepository assessmentRepository;
    private final AssessmentCandidateRepository assessmentCandidateRepository;
    private final AssessmentMemberRepository assessmentMemberRepository;
    private final AssessmentScheduleProctorRepository assessmentScheduleProctorRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserRoleQueryRepository userRoleQueryRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional(readOnly = true)
    public List<AssessmentCandidateDto> execute(ViewAssessmentCandidatesQuery input) {
        Assessment assessment = assessmentRepository.findById(input.assessmentId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentCandidateMessages.ASSESSMENT_FOUND));
        authorize(assessment, input.scheduleId());

        List<AssessmentCandidate> candidates = assessmentCandidateRepository.findByAssessmentId(assessment.getId()).stream()
            .filter(candidate -> input.scheduleId() == null
                || input.scheduleId().equals(candidate.getScheduleId()))
            .filter(candidate -> input.status() == null
                || input.status().equals(candidate.getStatus()))
            .toList();
        return AssessmentCandidateDtoMapper.toDtoList(candidates);
    }

    // The school (SCHOOL_ADMIN) and the CHAIR of the assessment can see every candidate. A teacher who is
    // NOT the CHAIR can only see them while being the proctor of exactly 1 specific assessment schedule --
    // scheduleId is mandatory, and this path does not let anyone see all candidates of the whole assessment
    // (so the proctor of one schedule cannot see the data of another schedule).
    private void authorize(Assessment assessment, java.util.UUID scheduleId) {
        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        UUID currentSchoolId = schoolUserRepository.findByUserId(currentUserId)
            .map(schoolUser -> schoolUser.getSchoolId())
            .orElse(null);
        boolean schoolAdmin = userRoleQueryRepository.findByUserIdWithRoleInfo(currentUserId).stream()
            .anyMatch(role -> "SCHOOL_ADMIN".equals(role.roleCode()));
        if (schoolAdmin && currentSchoolId != null && currentSchoolId.equals(assessment.getSchoolId())) {
            return;
        }
        if (assessmentMemberRepository.existsByAssessmentIdAndUserIdAndRole(assessment.getId(), currentUserId, AssessmentMemberRole.CHAIR)) {
            return;
        }
        if (scheduleId != null && assessmentScheduleProctorRepository.existsByScheduleIdAndTeacherId(scheduleId, currentUserId)) {
            return;
        }
        throw new ForbiddenException(AssessmentCandidateMessages.ACCESS_DENIED);
    }
}
