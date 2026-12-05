package com.sep.vox.domain.message;

public final class GradeLevelMessages {
    public static final MessageKey ACCOUNT_DOES_NOT_EXIST_OR_LOCKED = new MessageKey("gradelevel.account-does-not-exist-or-locked");
    public static final MessageKey ONLY_SYSTEM_ADMIN_CAN_CREATE_GRADE = new MessageKey("gradelevel.only-system-admin-can-create-grade");
    public static final MessageKey GRADE_LEVEL_CODE_ALREADY_EXISTS = new MessageKey("gradelevel.grade-level-code-already-exists");
    public static final MessageKey GRADE_LEVEL_ORDER_ALREADY_USE = new MessageKey("gradelevel.grade-level-order-already-use");
    public static final MessageKey GRADE_LEVEL_CODE_OR_ORDER_ALREADY = new MessageKey("gradelevel.grade-level-code-or-order-already");
    public static final MessageKey GRADE_LEVEL_NOT_FOUND_ID = new MessageKey("gradelevel.grade-level-not-found-id");
    public static final MessageKey GRADE_LEVEL_NOT_FOUND = new MessageKey("gradelevel.grade-level-not-found");
    public static final MessageKey ONLY_SYSTEM_ADMIN_CAN_DELETE_GRADE = new MessageKey("gradelevel.only-system-admin-can-delete-grade");
    public static final MessageKey CANNOT_DELETE_BECAUSE_SCHOOLS_ARE_USING = new MessageKey("gradelevel.cannot-delete-because-schools-are-using");
    public static final MessageKey ONLY_SYSTEM_ADMIN_CAN_EDIT_GRADE = new MessageKey("gradelevel.only-system-admin-can-edit-grade");
    public static final MessageKey GRADE_LEVEL_NAME_MUST_NOT_EMPTY = new MessageKey("gradelevel.grade-level-name-must-not-empty");
    public static final MessageKey GRADE_LEVEL_NAME_MUST_NOT_EXCEED = new MessageKey("gradelevel.grade-level-name-must-not-exceed");
    public static final MessageKey DESCRIPTION_MUST_NOT_EXCEED_2048_CHARACTERS = new MessageKey("gradelevel.description-must-not-exceed-2048-characters");
    public static final MessageKey GRADE_LEVEL_ORDER_MUST_GREATER_THAN = new MessageKey("gradelevel.grade-level-order-must-greater-than");

    private GradeLevelMessages() {
    }
}
