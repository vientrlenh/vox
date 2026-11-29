package com.sep.vox.domain.service.personalization;

/**
 * The length cap of ONE practice session by the band BEING PRACTISED (package design 6 section 4.1: band 1-2 → 720s,
 * band 3 → 900s, band 4+ → 1200s).
 *
 * <p>Different in nature from the subscription quota: that is a COMMERCIAL limit (how much the school bought), this is
 * a PEDAGOGICAL limit (how long is reasonable to practise continuously at this band). BOTH must apply, taking the
 * smaller -- with only the plan quota, a student who has just started could still be pushed into a 20-minute session.
 *
 * <p>The band is the one the student CHOSE for this session, not a band the system guessed.
 */
public final class PracticeSessionBudgetPolicy {

    private PracticeSessionBudgetPolicy() {
    }

    public static int sessionSecondsCapForBand(int bandOrder, int bandCount) {
        // Divide by the PROPORTIONAL position on the scale, no hard cut at band 2/3: with 6 bands it gives exactly
        // 720/720/900/1200/1200/1200 as before, and with another scale it stretches along.
        double ratio = (double) bandOrder / Math.max(1, bandCount);
        if (ratio <= 1.0 / 3) {
            return 720;
        }
        return ratio <= 1.0 / 2 ? 900 : 1200;
    }
}
