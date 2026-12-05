package com.sep.vox.domain.message;

public final class SubscriptionMessages {
    public static final MessageKey PLAN_NOT_FOUND = new MessageKey("subscription.plan-not-found");
    public static final MessageKey PLAN_DRAFT_STATUS_MUST_HARD_DELETED_NOT_ARCHIVED = new MessageKey("subscription.plan-draft-status-must-hard-deleted-not-archived");
    public static final MessageKey PLAN_ALREADY_ARCHIVED = new MessageKey("subscription.plan-already-archived");
    public static final MessageKey SCHOOLS_USING_PLAN_CHOOSE_REPLACEMENT_PLAN_WAIT_UNTIL = new MessageKey("subscription.schools-using-plan-choose-replacement-plan-wait-until");
    public static final MessageKey PLAN_REPLACEMENT_ANOTHER_PLAN_CHOOSE_NEXT_REPLACEMENT_PLAN = new MessageKey("subscription.plan-replacement-another-plan-choose-next-replacement-plan");
    public static final MessageKey REPLACEMENT_PLAN_NOT_FOUND = new MessageKey("subscription.replacement-plan-not-found");
    public static final MessageKey SCHOOL_HAS_NO_ACTIVE_SUBSCRIPTION_CANCEL = new MessageKey("subscription.school-has-no-active-subscription-cancel");
    public static final MessageKey SUBSCRIPTION_ALREADY_CANCELLED = new MessageKey("subscription.subscription-already-cancelled");
    public static final MessageKey SCHOOL_HAS_PAID_FOLLOWING_PERIOD_RUNNING_UNTIL_SO = new MessageKey("subscription.school-has-paid-following-period-running-until-so");
    public static final MessageKey REPLACEMENT_PLAN_CREATED_PLAN_SALE = new MessageKey("subscription.replacement-plan-created-plan-sale");
    public static final MessageKey PLAN_MUST_HAVE_LEAST_ONE_QUOTA = new MessageKey("subscription.plan-must-have-least-one-quota");
    public static final MessageKey QUOTA_TYPE_DECLARED_MORE_THAN_ONCE_SAME_PLAN = new MessageKey("subscription.quota-type-declared-more-than-once-same-plan");
    public static final MessageKey PLAN_DRAFT_STATUS_HARD_DELETED_PUBLISHED_PLAN_MUST = new MessageKey("subscription.plan-draft-status-hard-deleted-published-plan-must");
    public static final MessageKey REASON_SUSPENDING_SUBSCRIPTION_REQUIRED = new MessageKey("subscription.reason-suspending-subscription-required");
    public static final MessageKey SUBSCRIPTION_NOT_FOUND = new MessageKey("subscription.subscription-not-found");
    public static final MessageKey ACTIVE_SUBSCRIPTION_SUSPENDED = new MessageKey("subscription.active-subscription-suspended");
    public static final MessageKey ASSESSMENT_SCHEDULE_PROGRESS_SCHOOL_SO_CANNOT_SUSPENDED_RIGHT = new MessageKey("subscription.assessment-schedule-progress-school-so-cannot-suspended-right");
    public static final MessageKey SCHOOL_HAS_NO_ACTIVE_SUBSCRIPTION = new MessageKey("subscription.school-has-no-active-subscription");
    public static final MessageKey SUBSCRIPTION_QUOTA_NOT_FOUND = new MessageKey("subscription.subscription-quota-not-found");
    public static final MessageKey INSUFFICIENT_SCHOOL_BALANCE_NEEDS_VND_BUT_VND_LEFT = new MessageKey("subscription.insufficient-school-balance-needs-vnd-but-vnd-left");
    public static final MessageKey SCHOOL_ID_MISSING = new MessageKey("subscription.school-id-missing");
    public static final MessageKey ACCESS_DENIED = new MessageKey("subscription.access-denied");
    public static final MessageKey AMOUNT_FUND_QUOTA_MUST_GREATER_THAN_0 = new MessageKey("subscription.amount-fund-quota-must-greater-than-0");
    public static final MessageKey SCHOOL_HAS_NEVER_SUBSCRIBED_PLAN_CHOOSE_PLAN_FROM = new MessageKey("subscription.school-has-never-subscribed-plan-choose-plan-from");
    public static final MessageKey PLAN_DRAFT_STATUS_PUBLISHED = new MessageKey("subscription.plan-draft-status-published");
    public static final MessageKey PLAN_MUST_HAVE_LEAST_ONE_QUOTA_BEFORE_PUBLISHED = new MessageKey("subscription.plan-must-have-least-one-quota-before-published");
    public static final MessageKey RENEWAL_PLAN_HAS_CHANGED_SINCE_YOU_VIEWED_PLEASE = new MessageKey("subscription.renewal-plan-has-changed-since-you-viewed-please");
    public static final MessageKey DISTRIBUTION_CEILING_MUST_BETWEEN_0_100_PERCENT = new MessageKey("subscription.distribution-ceiling-must-between-0-100-percent");
    public static final MessageKey SUBSCRIPTION_NOT_CURRENTLY_SUSPENDED = new MessageKey("subscription.subscription-not-currently-suspended");
    public static final MessageKey ARCHIVED_PLAN_NEEDS_REPLACEMENT_PLAN = new MessageKey("subscription.archived-plan-needs-replacement-plan");
    public static final MessageKey PLAN_EDITED_WHILE_DRAFT_STATUS_PUBLISHED_PLAN_MUST = new MessageKey("subscription.plan-edited-while-draft-status-published-plan-must");
    public static final MessageKey PLAN_NAME_MUST_NOT_EMPTY = new MessageKey("subscription.plan-name-must-not-empty");
    public static final MessageKey PLAN_NAME_MUST_NOT_EXCEED_CHARACTERS = new MessageKey("subscription.plan-name-must-not-exceed-characters");
    public static final MessageKey PLAN_DESCRIPTION_MUST_NOT_EMPTY = new MessageKey("subscription.plan-description-must-not-empty");
    public static final MessageKey PLAN_DESCRIPTION_MUST_NOT_EXCEED_CHARACTERS = new MessageKey("subscription.plan-description-must-not-exceed-characters");
    public static final MessageKey PLAN_PRICE_MUST_NOT_NEGATIVE = new MessageKey("subscription.plan-price-must-not-negative");
    public static final MessageKey PLAN_PRICE_MUST_WHOLE_VND_AMOUNT_NO_DECIMAL = new MessageKey("subscription.plan-price-must-whole-vnd-amount-no-decimal");
    public static final MessageKey PLAN_PRICE_EXCEEDS_ALLOWED_LIMIT_MAXIMUM_999_999 = new MessageKey("subscription.plan-price-exceeds-allowed-limit-maximum-999-999");
    public static final MessageKey NUMBER_PLAN_CYCLES_MUST_GREATER_THAN_0 = new MessageKey("subscription.number-plan-cycles-must-greater-than-0");
    public static final MessageKey NUMBER_MINUTES_TEST_MUST_GREATER_THAN_0 = new MessageKey("subscription.number-minutes-test-must-greater-than-0");

    private SubscriptionMessages() {
    }
}
