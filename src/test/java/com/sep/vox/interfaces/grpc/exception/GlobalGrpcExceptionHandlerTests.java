package com.sep.vox.interfaces.grpc.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.i18n.LocaleContextHolder;

import com.sep.vox.application.exception.BusinessRuleViolationException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.domain.message.CommonMessages;
import com.sep.vox.interfaces.shared.locale.Messages;
import com.sep.vox.support.MessageTestSupport;

import io.grpc.Status;
import io.grpc.StatusException;

class GlobalGrpcExceptionHandlerTests {

    private final Messages messages = new Messages(MessageTestSupport.realBundles());
    private final GlobalGrpcExceptionHandler handler = new GlobalGrpcExceptionHandler(messages);

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    private StatusException handleIn(Locale locale, Throwable exception) {
        LocaleContextHolder.setLocale(locale);
        return handler.handleException(exception);
    }

    @Test
    @DisplayName("business_rule_violation_answers_failed_precondition_with_localised_description")
    void business_rule_violation_answers_failed_precondition_with_localised_description() {
        MessageTestSupport.assertLocalised(locale -> {
            StatusException result = handleIn(locale, new BusinessRuleViolationException(CommonMessages.ACCESS_DENIED));

            assertThat(result.getStatus().getCode()).isEqualTo(Status.Code.FAILED_PRECONDITION);
            assertThat(result.getStatus().getDescription())
                    .isEqualTo(MessageTestSupport.text(CommonMessages.ACCESS_DENIED, locale));
        });
    }

    @Test
    @DisplayName("description_is_vietnamese_when_the_call_locale_is_vi_and_english_otherwise")
    void description_is_vietnamese_when_the_call_locale_is_vi_and_english_otherwise() {
        String vietnamese = handleIn(MessageTestSupport.VIETNAMESE,
                new ResourceNotFoundException(CommonMessages.ACCESS_DENIED)).getStatus().getDescription();
        String english = handleIn(MessageTestSupport.ENGLISH,
                new ResourceNotFoundException(CommonMessages.ACCESS_DENIED)).getStatus().getDescription();

        assertThat(vietnamese)
                .isEqualTo(MessageTestSupport.text(CommonMessages.ACCESS_DENIED, MessageTestSupport.VIETNAMESE));
        assertThat(english).isEqualTo("Access permission is invalid").isNotEqualTo(vietnamese);
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("mappedExceptions")
    @DisplayName("each_mapped_exception_keeps_its_grpc_status_in_both_languages")
    void each_mapped_exception_keeps_its_grpc_status_in_both_languages(
            Supplier<Throwable> exception, Status.Code expected) {
        MessageTestSupport.assertLocalised(locale ->
                assertThat(handleIn(locale, exception.get()).getStatus().getCode()).isEqualTo(expected));
    }

    static Stream<Arguments> mappedExceptions() {
        return Stream.of(
                Arguments.of((Supplier<Throwable>) () -> new ResourceNotFoundException(CommonMessages.ACCESS_DENIED),
                        Status.Code.NOT_FOUND),
                Arguments.of((Supplier<Throwable>) () -> new ResourceDuplicatedException(CommonMessages.ACCESS_DENIED),
                        Status.Code.ALREADY_EXISTS),
                Arguments.of((Supplier<Throwable>) () -> new ForbiddenException(CommonMessages.ACCESS_DENIED),
                        Status.Code.PERMISSION_DENIED),
                Arguments.of((Supplier<Throwable>) () -> new UnauthorizedException(CommonMessages.ACCESS_DENIED),
                        Status.Code.UNAUTHENTICATED),
                Arguments.of((Supplier<Throwable>) () -> new IllegalArgumentException("bad"),
                        Status.Code.INVALID_ARGUMENT));
    }

    @Test
    @DisplayName("non_localizable_exception_gets_the_internal_description_in_both_languages")
    void non_localizable_exception_gets_the_internal_description_in_both_languages() {
        MessageTestSupport.assertLocalised(locale -> {
            StatusException result = handleIn(locale, new IllegalArgumentException("secret detail"));

            assertThat(result.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
            assertThat(result.getStatus().getDescription())
                    .isEqualTo(MessageTestSupport.text(CommonMessages.INTERNAL, locale));
        });
    }

    @Test
    @DisplayName("unknown_exception_is_left_to_other_handlers")
    void unknown_exception_is_left_to_other_handlers() {
        assertThat(handler.handleException(new RuntimeException("x"))).isNull();
    }
}
