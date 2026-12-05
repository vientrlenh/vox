package com.sep.vox.domain.message;

public final class OrderMessages {
    public static final MessageKey ORDER_NOT_FOUND = new MessageKey("order.order-not-found");
    public static final MessageKey ACCESS_DENIED = new MessageKey("order.access-denied");
    public static final MessageKey ORDER_NO_LONGER_AWAITING_PAYMENT_SO_IT = new MessageKey("order.order-no-longer-awaiting-payment-so-it");
    public static final MessageKey THIS_ORDER_ALREADY_PAID_AND_SYSTEM_RECORDING = new MessageKey("order.this-order-already-paid-and-system-recording");
    public static final MessageKey ORDER_JUST_OPENED_PAYMENT_SESSION_THAT_GATEWAY = new MessageKey("order.order-just-opened-payment-session-that-gateway");
    public static final MessageKey ORDER_PENDING_PAYMENT_SESSION_THAT_GATEWAY_DOES = new MessageKey("order.order-pending-payment-session-that-gateway-does");
    public static final MessageKey PAYMENT_ATTEMPT_ORDER_NOT_FOUND = new MessageKey("order.payment-attempt-order-not-found");
    public static final MessageKey THIS_ORDER_JUST_PAID_AND_SYSTEM_RECORDING = new MessageKey("order.this-order-just-paid-and-system-recording");
    public static final MessageKey SCHOOLS_SUBSCRIPTION_SUSPENDED_SO_NEW_ORDER_CANNOT = new MessageKey("order.schools-subscription-suspended-so-new-order-cannot");
    public static final MessageKey PLAN_NOT_FOUND = new MessageKey("order.plan-not-found");
    public static final MessageKey THIS_PLAN_NOT_CURRENTLY_ON_SALE = new MessageKey("order.this-plan-not-currently-on-sale");
    public static final MessageKey SCHOOL_SUBSCRIPTION_ORDER_AWAITING_PAYMENT_COMPLETE_OR = new MessageKey("order.school-subscription-order-awaiting-payment-complete-or");
    public static final MessageKey SCHOOL_ALREADY_PAID_PERIOD_WAITING_FOR_ITS = new MessageKey("order.school-already-paid-period-waiting-for-its");
    public static final MessageKey SCHOOL_NO_ACTIVE_SUBSCRIPTION_TOP_UP = new MessageKey("order.school-no-active-subscription-top-up");
    public static final MessageKey TOP_UP_AMOUNT_EXCEEDS_ALLOWED_LIMIT = new MessageKey("order.top-up-amount-exceeds-allowed-limit");
    public static final MessageKey TOP_UP_AMOUNT_MUST_NOT_EMPTY = new MessageKey("order.top-up-amount-must-not-empty");
    public static final MessageKey TOP_UP_AMOUNT_MUST_GREATER_THAN_0 = new MessageKey("order.top-up-amount-must-greater-than-0");
    public static final MessageKey TOP_UP_AMOUNT_MUST_WHOLE_VND_AMOUNT = new MessageKey("order.top-up-amount-must-whole-vnd-amount");
    public static final MessageKey REQUESTED_ORDER_WAS_NOT_FOUND = new MessageKey("order.requested-order-was-not-found");
    public static final MessageKey YOU_ARE_NOT_ALLOWED_ACCESS_THIS_ORDER = new MessageKey("order.you-are-not-allowed-access-this-order");

    private OrderMessages() {
    }
}
