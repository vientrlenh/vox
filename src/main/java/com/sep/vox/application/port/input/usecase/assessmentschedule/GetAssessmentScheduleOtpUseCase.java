package com.sep.vox.application.port.input.usecase.assessmentschedule;

import com.sep.vox.domain.message.AssessmentScheduleMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;

import com.sep.vox.domain.model.assessment.Assessment;
import com.sep.vox.domain.model.assessment.AssessmentSchedule;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.sep.vox.application.common.CacheKey;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.query.assessmentschedule.GetAssessmentScheduleOtpQuery;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.CacheManagerPort;
import com.sep.vox.application.port.output.OneTimePasswordPort;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.application.query.repository.UserRoleQueryRepository;
import com.sep.vox.application.response.input.assessmentschedule.GetAssessmentScheduleOtpResponse;
import com.sep.vox.domain.repository.AssessmentRepository;
import com.sep.vox.domain.repository.AssessmentScheduleProctorRepository;
import com.sep.vox.domain.repository.AssessmentScheduleRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;

@Service
@RequiredArgsConstructor
public class GetAssessmentScheduleOtpUseCase implements IUseCase<GetAssessmentScheduleOtpQuery, GetAssessmentScheduleOtpResponse> {

    private static final int OTP_LENGTH = 8;
    private static final Duration TTL = Duration.ofSeconds(60);

    private final AssessmentScheduleRepository assessmentScheduleRepository;
    private final AssessmentScheduleProctorRepository assessmentScheduleProctorRepository;
    private final AssessmentRepository assessmentRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final UserRoleQueryRepository userRoleQueryRepository;
    private final OneTimePasswordPort oneTimePasswordPort;
    private final CacheManagerPort cacheManagerPort;
    private final UserContextPort userContextPort;

    @Override
    public GetAssessmentScheduleOtpResponse execute(GetAssessmentScheduleOtpQuery input) {
        Instant now = Instant.now();
        UUID userId = userContextPort.getCurrentAuthenticatedUserId();
        AssessmentSchedule schedule = assessmentScheduleRepository.findByIdAndInSchedule(input.scheduleId(), now)
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentScheduleMessages.REQUESTED_ASSESSMENT_SCHEDULE_WAS_NOT_FOUND));

        if (!schedule.getAssessmentId().equals(input.assessmentId())) {
            throw new LocalizedIllegalArgumentException(AssessmentScheduleMessages.REQUESTED_ASSESSMENT_SCHEDULE_DOES_NOT_BELONG);
        }

        Assessment assessment = assessmentRepository.findById(schedule.getAssessmentId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentScheduleMessages.ASSESSMENT_ASSESSMENT_SCHEDULE_NOT_FOUND));
        if (!hasAccess(input.scheduleId(), assessment.getSchoolId(), userId)) {
            throw new ForbiddenException(AssessmentScheduleMessages.YOU_NOT_PROCTOR_ASSESSMENT_SCHEDULE);
        }

        String otpKey = CacheKey.assessmentScheduleOtpKey(input.scheduleId());
        String otp = oneTimePasswordPort.generate(OTP_LENGTH);
        otp = cacheManagerPort.saveIfAbsentAndGet(otpKey, otp, TTL);
        Long expiresSeconds = cacheManagerPort.getRemainingTtl(otpKey);

        return new GetAssessmentScheduleOtpResponse(otp, expiresSeconds);
    }

    private boolean hasAccess(UUID scheduleId, UUID assessmentSchoolId, UUID currentUserId) {
        if (assessmentScheduleProctorRepository.existsByScheduleIdAndTeacherId(scheduleId, currentUserId)) {
            return true;
        }

        UUID currentSchoolId = schoolUserRepository.findByUserId(currentUserId)
            .map(schoolUser -> schoolUser.getSchoolId())
            .orElse(null);
        boolean isSchoolAdmin = userRoleQueryRepository.findByUserIdWithRoleInfo(currentUserId).stream()
            .anyMatch(role -> "SCHOOL_ADMIN".equals(role.roleCode()));
        return isSchoolAdmin && currentSchoolId != null && currentSchoolId.equals(assessmentSchoolId);
    }
}
