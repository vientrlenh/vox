package com.sep.vox.application.port.input.usecase.assessmentcandidate;

import com.sep.vox.domain.message.AssessmentCandidateMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.model.assessment.AssessmentCandidate;
import com.sep.vox.domain.model.assessment.AssessmentSchedule;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.assessmentcandidate.UpdateAssessmentCandidateStatusCommand;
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
import com.sep.vox.domain.repository.AssessmentScheduleRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;

@Service
@RequiredArgsConstructor
public class UpdateAssessmentCandidateStatusUseCase implements IUseCase<UpdateAssessmentCandidateStatusCommand, AssessmentCandidateDto> {

    private final AssessmentCandidateRepository assessmentCandidateRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentScheduleRepository assessmentScheduleRepository;
    private final AssessmentScheduleProctorRepository assessmentScheduleProctorRepository;
    private final AssessmentMemberRepository assessmentMemberRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserRoleQueryRepository userRoleQueryRepository;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public AssessmentCandidateDto execute(UpdateAssessmentCandidateStatusCommand input) {
        AssessmentCandidate candidate = assessmentCandidateRepository.findById(input.candidateId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentCandidateMessages.CANDIDATE_FOUND));
        Assessment assessment = assessmentRepository.findById(candidate.getAssessmentId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentCandidateMessages.ASSESSMENT_CANDIDATE_FOUND));
        if (candidate.getScheduleId() == null) {
            throw new LocalizedIllegalArgumentException(AssessmentCandidateMessages.CANDIDATE_PLACED_ASSESSMENT_SCHEDULE);
        }

        UUID currentUserId = userContextPort.getCurrentAuthenticatedUserId();
        if (!hasAttendanceAccess(assessment, candidate.getScheduleId(), currentUserId)) {
            throw new ForbiddenException(AssessmentCandidateMessages.PROCTOR_ASSESSMENT_SCHEDULE);
        }

        AssessmentSchedule schedule = assessmentScheduleRepository.findById(candidate.getScheduleId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentCandidateMessages.ASSESSMENT_SCHEDULE_CANDIDATE_FOUND));
        Instant now = Instant.now();
        requireInsideAttendanceWindow(schedule, now);

        candidate.setStatus(input.status());
        candidate.setUpdatedAt(now);
        candidate.setUpdatedBy(currentUserId);
        return AssessmentCandidateDtoMapper.toDto(assessmentCandidateRepository.save(candidate));
    }

    private void requireInsideAttendanceWindow(AssessmentSchedule schedule, Instant now) {
        Instant windowStart = schedule.getStartDate().minus(30, ChronoUnit.MINUTES);
        Instant windowEnd = schedule.getEndDate();
        if (now.isBefore(windowStart) || now.isAfter(windowEnd)) {
            throw new LocalizedIllegalArgumentException(AssessmentCandidateMessages.ATTENDANCE_MARKED_FROM_30_MINUTES_BEFORE);
        }
    }

    private boolean hasAttendanceAccess(Assessment assessment, UUID scheduleId, UUID currentUserId) {
        if (assessmentScheduleProctorRepository.existsByScheduleIdAndTeacherId(scheduleId, currentUserId)) {
            return true;
        }
        // The CHAIR of the assessment can also mark attendance -- for a class test the teacher who owns the test is the
        // CHAIR, not necessarily the proctor assigned to each schedule.
        if (assessmentMemberRepository.existsByAssessmentIdAndUserIdAndRole(assessment.getId(), currentUserId, AssessmentMemberRole.CHAIR)) {
            return true;
        }

        UUID currentSchoolId = schoolUserRepository.findByUserId(currentUserId)
            .map(schoolUser -> schoolUser.getSchoolId())
            .orElse(null);
        boolean isSchoolAdmin = userRoleQueryRepository.findByUserIdWithRoleInfo(currentUserId).stream()
            .anyMatch(role -> "SCHOOL_ADMIN".equals(role.roleCode()));
        return isSchoolAdmin && currentSchoolId != null && currentSchoolId.equals(assessment.getSchoolId());
    }
}
