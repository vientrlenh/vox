package com.sep.vox.application.port.input.usecase.assessmentsession;

import com.sep.vox.domain.message.AssessmentSessionMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.model.assessment.Assessment;
import com.sep.vox.domain.model.assessment.AssessmentCandidate;
import com.sep.vox.domain.model.assessment.AssessmentSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.common.StringNormalization;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.command.assessmentsession.FlagAssessmentSessionCommand;
import com.sep.vox.application.port.input.service.AssessmentSessionModerationAccessService;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.domain.repository.AssessmentCandidateRepository;
import com.sep.vox.domain.repository.AssessmentRepository;
import com.sep.vox.domain.repository.AssessmentSessionRepository;

@Service
@RequiredArgsConstructor
public class FlagAssessmentSessionUseCase implements IUseCase<FlagAssessmentSessionCommand, java.util.UUID> {

    private final AssessmentSessionRepository assessmentSessionRepository;
    private final AssessmentCandidateRepository assessmentCandidateRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentSessionModerationAccessService moderationAccessService;

    @Override
    @Transactional
    public java.util.UUID execute(FlagAssessmentSessionCommand input) {
        AssessmentSession session = assessmentSessionRepository.findById(input.sessionId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentSessionMessages.ASSESSMENT_SESSION_NOT_FOUND));
        AssessmentCandidate candidate = assessmentCandidateRepository.findById(session.getCandidateId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentSessionMessages.CANDIDATE_ASSESSMENT_SESSION_NOT_FOUND));
        Assessment assessment = assessmentRepository.findById(session.getAssessmentId())
            .orElseThrow(() -> new ResourceNotFoundException(AssessmentSessionMessages.SESSION_ASSESSMENT_NOT_FOUND));

        moderationAccessService.authorize(assessment, candidate);

        if (input.flagged()) {
            String reason = StringNormalization.trimAndCollapseSpaces(input.reason());
            if (reason == null || reason.isBlank()) {
                throw new LocalizedIllegalArgumentException(AssessmentSessionMessages.REASON_REQUIRED_WHEN_FLAGGING_SUSPICIOUS);
            }
            session.setFlagReason(reason);
        } else {
            session.setFlagReason(null);
        }
        session.setFlagged(input.flagged());
        assessmentSessionRepository.save(session);
        return session.getId();
    }
}
