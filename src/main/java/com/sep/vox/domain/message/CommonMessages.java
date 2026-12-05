package com.sep.vox.domain.message;

public final class CommonMessages {
    public static final MessageKey INTERNAL = new MessageKey("common.internal");
    public static final MessageKey ACCESS_DENIED = new MessageKey("common.access-denied");
    public static final MessageKey AUTHENTICATION_STATE_INVALID = new MessageKey("common.authentication.state-invalid");
    public static final MessageKey UNSUPPORTED_MEDIA_TYPE = new MessageKey("common.unsupported-media-type");
    public static final MessageKey TIME_FORMAT_INVALID = new MessageKey("common.time.format-invalid");
    public static final MessageKey BODY_NOT_JSON = new MessageKey("common.body.not-json");
    public static final MessageKey VALUE_TYPE_MISMATCH = new MessageKey("common.value.type-mismatch");
    public static final MessageKey VALUE_FORMAT_MISMATCH = new MessageKey("common.value.format-mismatch");
    public static final MessageKey VALUE_NOT_ACCEPTED = new MessageKey("common.value.not-accepted");
    public static final MessageKey PARAMETER_REQUIRED = new MessageKey("common.parameter.required");

    private CommonMessages() {
    }
}
