package com.sep.vox.domain.message;

public final class PaymentMessages {
    public static final MessageKey PAYMENT_GATEWAY_NOT_CONFIGURED_ON_SYSTEM_PLEASE = new MessageKey("payment.payment-gateway-not-configured-on-system-please");
    public static final MessageKey THIS_ORDER_ALREADY_PAID_AND_SYSTEM_RECORDING = new MessageKey("payment.this-order-already-paid-and-system-recording");
    public static final MessageKey ORDER_JUST_OPENED_PAYMENT_SESSION_THAT_GATEWAY = new MessageKey("payment.order-just-opened-payment-session-that-gateway");
    public static final MessageKey ORDER_PENDING_PAYMENT_SESSION_PLEASE_COMPLETE_THAT = new MessageKey("payment.order-pending-payment-session-please-complete-that");
    public static final MessageKey ORDER_NO_AMOUNT_PAY_SO_PAYMENT_SESSION = new MessageKey("payment.order-no-amount-pay-so-payment-session");
    public static final MessageKey PAYMENT_ATTEMPT_THAT_WAS_JUST_CREATED_WAS = new MessageKey("payment.payment-attempt-that-was-just-created-was");
    public static final MessageKey ORDER_NOT_FOUND = new MessageKey("payment.order-not-found");
    public static final MessageKey ACCESS_DENIED = new MessageKey("payment.access-denied");
    public static final MessageKey ORDER_NO_LONGER_AWAITING_PAYMENT = new MessageKey("payment.order-no-longer-awaiting-payment");
    public static final MessageKey ORDERS_PAYMENT_PERIOD_EXPIRED_PLEASE_PLACE_NEW = new MessageKey("payment.orders-payment-period-expired-please-place-new");
    public static final MessageKey CALLBACK_INVALID = new MessageKey("payment.callback-invalid");

    private PaymentMessages() {
    }
}
