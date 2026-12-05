package com.sep.vox.domain.message;

public final class UserMessages {
    public static final MessageKey PREFERRED_LANGUAGE_MUST_NOT_EMPTY = new MessageKey("user.preferred-language-must-not-empty");
    public static final MessageKey USER_NOT_FOUND = new MessageKey("user.user-not-found");
    public static final MessageKey ACCOUNT_NOT_ACTIVE = new MessageKey("user.account-not-active");
    public static final MessageKey PHONE_NUMBER_ALREADY_EXISTS = new MessageKey("user.phone-number-already-exists");
    public static final MessageKey AT_LEAST_ONE_FIELD_MUST_PROVIDED_UPDATE = new MessageKey("user.at-least-one-field-must-provided-update");
    public static final MessageKey FULL_NAME_MUST_NOT_EMPTY = new MessageKey("user.full-name-must-not-empty");
    public static final MessageKey PHONE_NUMBER_MUST_NOT_EMPTY = new MessageKey("user.phone-number-must-not-empty");
    public static final MessageKey STUDENTS_AVATAR_UPDATED_BY_SCHOOL = new MessageKey("user.students-avatar-updated-by-school");
    public static final MessageKey REQUESTED_USER_WAS_NOT_FOUND = new MessageKey("user.requested-user-was-not-found");

    private UserMessages() {
    }
}
