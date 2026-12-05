package com.sep.vox.domain.message;

public final class AssessmentItemResponseMessages {
    public static final MessageKey ANSWER_NOT_FOUND_SO_TERMINATION_REASON = new MessageKey("assessmentitemresponse.answer-not-found-so-termination-reason");
    public static final MessageKey ASSESSMENT_SESSION_NOT_FOUND_RECORDED_TURN = new MessageKey("assessmentitemresponse.assessment-session-not-found-recorded-turn");
    public static final MessageKey SESSIONID_MISSING_FROM_TURN_PAYLOAD = new MessageKey("assessmentitemresponse.sessionid-missing-from-turn-payload");
    public static final MessageKey ANSWERID_MISSING_FROM_TURN_PAYLOAD = new MessageKey("assessmentitemresponse.answerid-missing-from-turn-payload");
    public static final MessageKey TURNORDER_MUST_GREATER_THAN_0 = new MessageKey("assessmentitemresponse.turnorder-must-greater-than-0");
    public static final MessageKey TURNTYPE_INVALID = new MessageKey("assessmentitemresponse.turntype-invalid");
    public static final MessageKey CANDIDATES_ANSWER_NOT_FOUND = new MessageKey("assessmentitemresponse.candidates-answer-not-found");
    public static final MessageKey TURN_UPDATE_NOT_FOUND = new MessageKey("assessmentitemresponse.turn-update-not-found");

    private AssessmentItemResponseMessages() {
    }
}
