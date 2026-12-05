package com.sep.vox.application.port.input.usecase.assessmentappeal;

import com.sep.vox.domain.message.AssessmentAppealMessages;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.port.input.service.AssessmentAppealAccessService;
import com.sep.vox.application.query.dto.AppealStatsInfo;
import com.sep.vox.application.query.repository.AssessmentAppealQueryRepository;
import com.sep.vox.domain.repository.SchoolUserRepository;

@Service
@RequiredArgsConstructor
public class ViewAssessmentAppealStatsUseCase {

    private final AssessmentAppealQueryRepository assessmentAppealQueryRepository;
    private final SchoolUserRepository schoolUserRepository;
    private final AssessmentAppealAccessService assessmentAppealAccessService;

    @Transactional(readOnly = true)
    public AppealStatsInfo execute() {
        UUID currentUserId = assessmentAppealAccessService.requireActiveUserId();
        UUID schoolId = schoolUserRepository.findByUserId(currentUserId)
            .map(schoolUser -> schoolUser.getSchoolId())
            .orElseThrow(() -> new ForbiddenException(AssessmentAppealMessages.ACCOUNT_DOES_NOT_BELONG_ANY_SCHOOL));
        return assessmentAppealQueryRepository.countByStatus(schoolId);
    }
}
