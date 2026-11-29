package com.sep.vox.application.port.input.service;

import com.sep.vox.domain.model.assessment.AssessmentResultAppeal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.domain.model.assessment.AssessmentAppealStatus;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResult;
import com.sep.vox.domain.model.assessment.AssessmentCandidateResultStatus;
import com.sep.vox.domain.repository.AssessmentCandidateResultRepository;
import com.sep.vox.domain.repository.AssessmentResultAppealRepository;

/**
 * G.3/G.4: shared logic to "finalize" one AssessmentCandidateResult, reused by both the job/mutation
 * that publishes results (G.3, bulk finalize) and the forced end on a late-detected violation (G.4,
 * finalize a single result right away) so that it is not written twice.
 */
@Service
@RequiredArgsConstructor
public class AssessmentCandidateResultFinalizationService {

    private final AssessmentCandidateResultRepository assessmentCandidateResultRepository;
    private final AssessmentResultAppealRepository assessmentResultAppealRepository;

    /**
     * G.4 case 1: a violation detected late for a session that already has a result (RELEASED/FINAL with a real
     * score, or any other status) - overwritten right away to INVALID + totalScore = 0,
     * without waiting until the assessment publishes its results. Does nothing if the session has never been graded
     * (no AssessmentCandidateResult yet) - that case is handled by the normal grading flow itself
     * (candidate.blockedAt is already set, so when grading finishes it ends up INVALID through G.2).
     */
    @Transactional
    public void invalidateNow(UUID sessionId, UUID actingUserId) {
        AssessmentCandidateResult result = assessmentCandidateResultRepository.findBySessionId(sessionId).orElse(null);
        if (result == null) {
            return;
        }

        Instant now = Instant.now();
        result.setStatus(AssessmentCandidateResultStatus.INVALID);
        result.setTotalScore(BigDecimal.ZERO.setScale(2));
        assessmentCandidateResultRepository.save(result);

        closeOpenAppeals(result.getId(), actingUserId, now);
    }

    /**
     * An assessment just invalidated because of a late-detected violation -> close (REJECTED) every appeal of this result that is
     * still being processed. If not closed, the appeal would hang and at publish time would force the result back to
     * RELEASED, "resurrecting" an invalidated assessment. REJECTED does not burn an appeal attempt (only PUBLISHED
     * counts), so it does not affect the quota if the result is restored later.
     */
    private void closeOpenAppeals(UUID candidateResultId, UUID actingUserId, Instant now) {
        if (candidateResultId == null) {
            return;
        }
        for (AssessmentResultAppeal appeal : assessmentResultAppealRepository.findByCandidateResultId(candidateResultId)) {
            if (appeal.getStatus() == AssessmentAppealStatus.PUBLISHED
                    || appeal.getStatus() == AssessmentAppealStatus.REJECTED) {
                continue;
            }
            appeal.setStatus(AssessmentAppealStatus.REJECTED);
            appeal.setDecisionNote("The appeal was closed because the assessment was invalidated after a violation was detected.");
            appeal.setResolvedBy(actingUserId);
            appeal.setResolvedAt(now);
            assessmentResultAppealRepository.save(appeal);
        }
    }
}
