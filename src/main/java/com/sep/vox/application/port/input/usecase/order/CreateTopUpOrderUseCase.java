package com.sep.vox.application.port.input.usecase.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sep.vox.application.port.input.command.order.CreateTopUpOrderCommand;
import com.sep.vox.application.port.input.usecase.IUseCase;
import com.sep.vox.application.port.output.ServiceFeePort;
import com.sep.vox.application.port.output.UserContextPort;
import com.sep.vox.domain.model.order.Order;
import com.sep.vox.domain.repository.OrderRepository;
import com.sep.vox.domain.repository.SchoolSubscriptionRepository;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.OrderMessages;

/**
 * Places an order to top up the school's balance. Replaces the old BuyTokensUseCase.
 *
 * <p>The biggest difference from the old flow: this use case grants NOTHING. BuyTokensUseCase added quota IMMEDIATELY and
 * wrote a PAID invoice directly without any gateway confirming the money had been collected (its own comment said so,
 * which is why it had to forbid every online method itself). Now the order just stays PENDING until the money really
 * arrives, so there is no longer any reason to distinguish payment methods at the point of placing the order.
 *
 * <p>A top-up order DELIBERATELY has no order_items: topping up does not buy any "item" to list, and the wallet
 * (school_balances.balance_vnd) is a single number that is not split by QuotaType. The old TokenPurchaseItem list existed
 * only because quota used to be split per type.
 */
@Service
@RequiredArgsConstructor
public class CreateTopUpOrderUseCase implements IUseCase<CreateTopUpOrderCommand, UUID> {

    // orders.total_amount_vnd is numeric(15,0). Capped by the TOTAL (fee included), not by the quota
    // amount alone: exceeding the limit only shows up at the DB layer as "numeric field overflow".
    private static final BigDecimal MAX_TOTAL_AMOUNT_VND = new BigDecimal("999999999999999");

    private final OrderRepository orderRepository;
    private final SchoolSubscriptionRepository schoolSubscriptionRepository;
    private final ServiceFeePort serviceFeePort;
    private final UserContextPort userContextPort;

    @Override
    @Transactional
    public UUID execute(CreateTopUpOrderCommand input) {
        UUID schoolId = userContextPort.getCurrentSchoolId();

        BigDecimal creditAmountVnd = validatedCreditAmount(input.creditAmountVnd());
        requireActiveSubscription(schoolId);
        BigDecimal serviceFeeVnd = serviceFeeOf(creditAmountVnd);
        requireWithinMaxTotal(creditAmountVnd, serviceFeeVnd);

        Instant now = Instant.now();
        Order savedOrder = orderRepository.save(Order.forTopUp(
            schoolId,
            "Top up balance",
            creditAmountVnd,
            serviceFeeVnd,
            now
        ));

        // No order_items are written: see the class Javadoc.
        return savedOrder.getId();
    }

    // The balance is only spent once the plan's quota is exhausted (OVERAGE_CHARGE), so topping up while no plan is running
    // puts money where it cannot be spent. The balance DOES survive across renewals -- blocking here blocks topping up TOO
    // EARLY, it does not attach the money to a plan.
    private void requireActiveSubscription(UUID schoolId) {
        boolean hasActiveSubscription = schoolSubscriptionRepository.findActiveBySchoolId(schoolId).isPresent();
        if (!hasActiveSubscription) {
            throw new LocalizedIllegalArgumentException(OrderMessages.SCHOOL_NO_ACTIVE_SUBSCRIPTION_TOP_UP);
        }
    }

    // The service fee is ADDED to the amount to pay, not carved out of the balance: if the school asks for 1,000,000 it
    // receives exactly 1,000,000 in the wallet and pays 1,200,000. The fee is rounded to whole dong because the column is
    // numeric(15,0) and the gateway only accepts integers -- rounding here instead of letting Postgres do it, so the stored
    // number equals the number used to compute the total.
    private BigDecimal serviceFeeOf(BigDecimal creditAmountVnd) {
        return creditAmountVnd
            .multiply(serviceFeePort.serviceFeeRatio())
            .setScale(0, RoundingMode.HALF_UP);
    }

    private static void requireWithinMaxTotal(BigDecimal creditAmountVnd, BigDecimal serviceFeeVnd) {
        if (creditAmountVnd.add(serviceFeeVnd).compareTo(MAX_TOTAL_AMOUNT_VND) > 0) {
            throw new LocalizedIllegalArgumentException(OrderMessages.TOP_UP_AMOUNT_EXCEEDS_ALLOWED_LIMIT);
        }
    }

    /**
     * Money through the gateway is a whole number of dong -- VND has no minor unit and both PayOS and SePay reject
     * decimals. Caught here instead of letting Postgres round silently: a school asking to top up 100,000.5 VND
     * and receiving 100,001 would end up with a balance that differs from the amount paid, and in the place that
     * is hardest to trace.
     */
    private static BigDecimal validatedCreditAmount(BigDecimal creditAmountVnd) {
        if (creditAmountVnd == null) {
            throw new LocalizedIllegalArgumentException(OrderMessages.TOP_UP_AMOUNT_MUST_NOT_EMPTY);
        }
        if (creditAmountVnd.signum() <= 0) {
            throw new LocalizedIllegalArgumentException(OrderMessages.TOP_UP_AMOUNT_MUST_GREATER_THAN_0);
        }
        if (creditAmountVnd.stripTrailingZeros().scale() > 0) {
            throw new LocalizedIllegalArgumentException(OrderMessages.TOP_UP_AMOUNT_MUST_WHOLE_VND_AMOUNT);
        }
        return creditAmountVnd;
    }
}
