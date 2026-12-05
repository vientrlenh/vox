package com.sep.vox.application.usecase.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sep.vox.application.port.input.command.order.CancelOrderCommand;
import com.sep.vox.application.port.input.service.PaymentProcessResolver;
import com.sep.vox.application.port.input.usecase.order.CancelOrderUseCase;
import com.sep.vox.application.port.output.PaymentProcessPort;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.application.response.output.PaymentLinkRemoteStatus;
import com.sep.vox.application.response.output.PaymentLinkStatusResult;
import com.sep.vox.domain.model.order.Order;
import com.sep.vox.domain.model.order.OrderStatus;
import com.sep.vox.domain.model.order.OrderType;
import com.sep.vox.domain.model.payment.PaymentProvider;
import com.sep.vox.domain.model.payment.PaymentRecord;
import com.sep.vox.domain.model.payment.PaymentStatus;
import com.sep.vox.domain.repository.OrderRepository;
import com.sep.vox.domain.repository.PaymentRecordRepository;
import com.sep.vox.domain.message.OrderMessages;
import com.sep.vox.support.MessageTestSupport;

/**
 * The MANUAL escape route when a school placed an order by mistake. It is the last gate: if it cannot close the
 * order, the only fix left is editing the DB by hand, because an open subscription order blocks the school from
 * placing a new one (uq_orders_one_open_subscription_order).
 *
 * <p>The rule throughout: close the order only when it is CERTAIN that no path can still bring in money. So both
 * sides must be checked -- never close while the session is alive, and never refuse while the session is dead.
 */
class CancelOrderUseCaseTests {

    private static final UUID SCHOOL_ID = UUID.randomUUID();
    private static final UUID ORDER_ID = UUID.randomUUID();

    private OrderRepository orderRepository;
    private PaymentRecordRepository paymentRecordRepository;
    private PaymentProcessPort paymentProcessPort;
    private CancelOrderUseCase useCase;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        paymentRecordRepository = mock(PaymentRecordRepository.class);
        paymentProcessPort = mock(PaymentProcessPort.class);
        UserContextPort userContextPort = mock(UserContextPort.class);

        when(paymentProcessPort.provider()).thenReturn(PaymentProvider.PAYOS);
        when(userContextPort.getCurrentSchoolId()).thenReturn(SCHOOL_ID);
        when(orderRepository.findByIdForUpdate(ORDER_ID)).thenReturn(Optional.of(pendingOrder()));

        useCase = new CancelOrderUseCase(
            orderRepository, paymentRecordRepository,
            new PaymentProcessResolver(List.of(paymentProcessPort)),
            userContextPort);
    }

    /**
     * An orphan row (the gateway has never seen the code) must NOT fall into the "session is still
     * alive" branch: cancelling a gateway code it does not know makes cancelPaymentLink return
     * false, and the school gets the message "wait for the order to expire" -- while that very
     * orphan row is what blocks expireIfOverdue, so the order would never expire.
     */
    @Test
    void should_cancel_when_the_gateway_has_never_heard_of_the_attempt() {
        PaymentRecord orphan = givenPendingAttempt(
            Instant.now().minus(10, ChronoUnit.MINUTES), PaymentLinkRemoteStatus.NOT_FOUND);

        useCase.execute(new CancelOrderCommand(ORDER_ID));

        assertThat(orphan.getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(paymentProcessPort, never()).cancelPaymentLink(anyString(), anyString());
        verify(orderRepository).save(any());
    }

    /**
     * The attempt was opened only a few seconds ago: NOT_FOUND right now is very likely just
     * createPaymentLink still in flight. Refusing the cancellation is CORRECT -- but the school
     * must be told to simply retry in a few minutes, not "wait for the order to expire".
     */
    @Test
    void should_refuse_to_cancel_an_attempt_that_was_just_opened() {
        PaymentRecord justOpened = givenPendingAttempt(
            Instant.now().minus(3, ChronoUnit.SECONDS), PaymentLinkRemoteStatus.NOT_FOUND);

        assertThatThrownBy(() -> useCase.execute(new CancelOrderCommand(ORDER_ID)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(OrderMessages.ORDER_JUST_OPENED_PAYMENT_SESSION_THAT_GATEWAY.key());
        assertThat(MessageTestSupport.text(OrderMessages.ORDER_JUST_OPENED_PAYMENT_SESSION_THAT_GATEWAY, MessageTestSupport.ENGLISH)).isEqualTo("The order has just opened a payment session that the gateway has not confirmed yet. Please try again in a few minutes.");
        assertThat(MessageTestSupport.text(OrderMessages.ORDER_JUST_OPENED_PAYMENT_SESSION_THAT_GATEWAY, MessageTestSupport.VIETNAMESE)).isEqualTo("\u0110\u01a1n h\u00e0ng v\u1eeba m\u1edf m\u1ed9t phi\u00ean thanh to\u00e1n m\u00e0 c\u1ed5ng thanh to\u00e1n ch\u01b0a x\u00e1c nh\u1eadn. Vui l\u00f2ng th\u1eed l\u1ea1i sau v\u00e0i ph\u00fat.");

        assertThat(justOpened.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(orderRepository, never()).save(any());
    }

    /** The gateway says the money was collected: never close the order, otherwise the payment is taken and nothing is delivered. */
    @Test
    void should_refuse_to_cancel_a_paid_order() {
        givenPendingAttempt(Instant.now().minus(10, ChronoUnit.MINUTES), PaymentLinkRemoteStatus.PAID);

        assertThatThrownBy(() -> useCase.execute(new CancelOrderCommand(ORDER_ID)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(OrderMessages.THIS_ORDER_ALREADY_PAID_AND_SYSTEM_RECORDING.key());
        assertThat(MessageTestSupport.text(OrderMessages.THIS_ORDER_ALREADY_PAID_AND_SYSTEM_RECORDING, MessageTestSupport.ENGLISH)).isEqualTo("This order has already been paid and the system is recording it. It cannot be cancelled.");
        assertThat(MessageTestSupport.text(OrderMessages.THIS_ORDER_ALREADY_PAID_AND_SYSTEM_RECORDING, MessageTestSupport.VIETNAMESE)).isEqualTo("\u0110\u01a1n h\u00e0ng n\u00e0y \u0111\u00e3 \u0111\u01b0\u1ee3c thanh to\u00e1n v\u00e0 h\u1ec7 th\u1ed1ng \u0111ang ghi nh\u1eadn. Kh\u00f4ng th\u1ec3 h\u1ee7y.");

        verify(orderRepository, never()).save(any());
    }

    /** The session is still alive and the gateway does not allow cancelling it (SePay always lands here): do not close the order. */
    @Test
    void should_refuse_to_cancel_when_a_live_session_cannot_be_closed() {
        givenPendingAttempt(Instant.now().minus(10, ChronoUnit.MINUTES), PaymentLinkRemoteStatus.PENDING);
        when(paymentProcessPort.cancelPaymentLink(anyString(), anyString())).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(new CancelOrderCommand(ORDER_ID)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(OrderMessages.ORDER_PENDING_PAYMENT_SESSION_THAT_GATEWAY_DOES.key());
        assertThat(MessageTestSupport.text(OrderMessages.ORDER_PENDING_PAYMENT_SESSION_THAT_GATEWAY_DOES, MessageTestSupport.ENGLISH)).isEqualTo("The order has a pending payment session that the gateway does not let you cancel early. Please complete that session or wait for the order to expire.");
        assertThat(MessageTestSupport.text(OrderMessages.ORDER_PENDING_PAYMENT_SESSION_THAT_GATEWAY_DOES, MessageTestSupport.VIETNAMESE)).isEqualTo("\u0110\u01a1n h\u00e0ng c\u00f3 m\u1ed9t phi\u00ean thanh to\u00e1n \u0111ang ch\u1edd m\u00e0 c\u1ed5ng thanh to\u00e1n kh\u00f4ng cho ph\u00e9p h\u1ee7y s\u1edbm. Vui l\u00f2ng ho\u00e0n t\u1ea5t phi\u00ean \u0111\u00f3 ho\u1eb7c ch\u1edd \u0111\u01a1n h\u00e0ng h\u1ebft h\u1ea1n.");

        verify(orderRepository, never()).save(any());
    }

    private PaymentRecord givenPendingAttempt(Instant createdAt, PaymentLinkRemoteStatus remoteStatus) {
        PaymentRecord attempt = PaymentRecord.forEBankingCheckout(
            ORDER_ID, new BigDecimal("500000"), PaymentProvider.PAYOS, "orphan-ref", createdAt);
        attempt.setId(UUID.randomUUID());
        when(paymentRecordRepository.findPendingByOrderId(ORDER_ID)).thenReturn(Optional.of(attempt));
        when(paymentRecordRepository.findById(attempt.getId())).thenReturn(Optional.of(attempt));
        when(paymentProcessPort.getPaymentLinkStatus("orphan-ref"))
            .thenReturn(new PaymentLinkStatusResult(remoteStatus));
        return attempt;
    }

    private static Order pendingOrder() {
        Order order = new Order();
        order.setId(ORDER_ID);
        order.setSchoolId(SCHOOL_ID);
        order.setType(OrderType.SUBSCRIPTION_REQUEST);
        order.setStatus(OrderStatus.PENDING);
        order.setTotalAmountVnd(new BigDecimal("500000"));
        order.setExpiresAt(Instant.now().plus(2, ChronoUnit.HOURS));
        return order;
    }
}
