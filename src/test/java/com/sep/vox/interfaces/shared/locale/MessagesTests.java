package com.sep.vox.interfaces.shared.locale;

import static com.sep.vox.support.MessageTestSupport.ENGLISH;
import static com.sep.vox.support.MessageTestSupport.VIETNAMESE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.context.support.AbstractMessageSource;
import org.springframework.context.support.StaticMessageSource;

import com.sep.vox.application.exception.BusinessRuleViolationException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.ServiceUnavailableException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.domain.message.AuthMessages;
import com.sep.vox.domain.message.CommonMessages;
import com.sep.vox.domain.message.Localizable;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.MessageKey;
import com.sep.vox.support.MessageTestSupport;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

class MessagesTests {

    private static final MessageKey ONLY_ENGLISH = new MessageKey("k.only-en");
    private static final MessageKey NEITHER = new MessageKey("k.none");
    private static final MessageKey WITH_ARGUMENT = new MessageKey("x.y");
    private static final MessageKey SAMPLE = new MessageKey("k.sample");
    private static final MessageKey ONE_PLACEHOLDER = new MessageKey("common.value.not-accepted");

    private final Messages realMessages = new Messages(MessageTestSupport.realBundles());
    private final Messages twinMessages = new Messages(englishWithVietnameseOverlay());
    private ListAppender<ILoggingEvent> logAppender;
    private Logger messagesLogger;

    @BeforeEach
    void attach_log_appender() {
        messagesLogger = (Logger) LoggerFactory.getLogger(Messages.class);
        logAppender = new ListAppender<>();
        logAppender.start();
        messagesLogger.addAppender(logAppender);
    }

    @AfterEach
    void detach_log_appender() {
        messagesLogger.detachAppender(logAppender);
    }

    @Test
    @DisplayName("renders Vietnamese with diacritics and fills the argument")
    void renders_vietnamese_with_diacritics_and_fills_the_argument() {
        String vietnamese = realMessages.get(VIETNAMESE, ONE_PLACEHOLDER, 10);
        String english = realMessages.get(ENGLISH, ONE_PLACEHOLDER, 10);

        assertThat(vietnamese).isEqualTo("Gi\u00e1 tr\u1ecb kh\u00f4ng h\u1ee3p l\u1ec7. C\u00e1c gi\u00e1 tr\u1ecb \u0111\u01b0\u1ee3c ch\u1ea5p nh\u1eadn: 10");
        assertThat(new String(vietnamese.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8)).isEqualTo(vietnamese);
        assertThat(english).isEqualTo("Invalid value. Accepted values: 10");
        assertThat(realMessages.get(VIETNAMESE, AuthMessages.CREDENTIALS_INVALID))
                .isEqualTo("Th\u00f4ng tin \u0111\u0103ng nh\u1eadp kh\u00f4ng ch\u00ednh x\u00e1c");
    }

    @Test
    @DisplayName("a key missing in Vietnamese returns the English text")
    void a_key_missing_in_vietnamese_returns_the_english_text() {
        assertThat(twinMessages.get(VIETNAMESE, ONLY_ENGLISH)).isEqualTo("English only");
    }

    @Test
    @DisplayName("a key in neither language raises NoSuchMessageException")
    void a_key_in_neither_language_raises_no_such_message_exception() {
        assertThatThrownBy(() -> twinMessages.get(VIETNAMESE, NEITHER)).isInstanceOf(NoSuchMessageException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"L\u1edbp {1}", "O'Brien", "100% {not a pattern}", "x"})
    @DisplayName("user-authored values pass through unchanged")
    void user_authored_values_pass_through_unchanged(String userValue) {
        assertThat(twinMessages.get(VIETNAMESE, WITH_ARGUMENT, userValue)).isEqualTo(userValue + " kh\u00f4ng h\u1ee3p l\u1ec7");
        assertThat(twinMessages.get(ENGLISH, WITH_ARGUMENT, userValue)).isEqualTo(userValue + " is invalid");
    }

    static Stream<Arguments> throwablesThatAreNotLocalizable() {
        return Stream.of(
                Arguments.of(new IllegalArgumentException("secret detail"), "secret detail"),
                Arguments.of(new NullPointerException("npe secret"), "npe secret"),
                Arguments.of(new RuntimeException("plain secret"), "plain secret"));
    }

    @ParameterizedTest
    @MethodSource("throwablesThatAreNotLocalizable")
    @DisplayName("a throwable that is not Localizable becomes the generic text and is logged once")
    void a_throwable_that_is_not_localizable_becomes_the_generic_text(Throwable error, String secret) {
        MessageTestSupport.assertLocalised(locale -> {
            logAppender.list.clear();
            String text = realMessages.of(error);
            String generic = MessageTestSupport.text(CommonMessages.INTERNAL, Locale.ENGLISH);

            assertThat(text).isEqualTo(generic).doesNotContain(secret);
            assertThat(logAppender.list).hasSize(1);
        });
    }

    @Test
    @DisplayName("the generic text follows the request locale")
    void the_generic_text_follows_the_request_locale() {
        Locale previous = org.springframework.context.i18n.LocaleContextHolder.getLocale();
        org.springframework.context.i18n.LocaleContextHolder.setLocale(VIETNAMESE);
        try {
            assertThat(realMessages.of(new RuntimeException("secret"))).isEqualTo("\u0110\u00e3 x\u1ea3y ra l\u1ed7i");
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.setLocale(previous);
        }
    }

    @Test
    @DisplayName("a Localizable throwable renders its key and arguments")
    void a_localizable_throwable_renders_its_key_and_arguments() {
        String text = realMessages.of(new ForbiddenException(ONE_PLACEHOLDER, 7));

        assertThat(text).isEqualTo("Invalid value. Accepted values: 7");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "User.Not-Found", "user not found", "user_not_found"})
    @DisplayName("MessageKey rejects blank and malformed keys")
    void message_key_rejects_blank_and_malformed_keys(String malformed) {
        assertThatThrownBy(() -> new MessageKey(malformed)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("MessageKey rejects null")
    void message_key_rejects_null() {
        assertThatThrownBy(() -> new MessageKey(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", "user.not-found", "a1.b-2"})
    @DisplayName("MessageKey accepts well-formed keys")
    void message_key_accepts_well_formed_keys(String wellFormed) {
        assertThat(new MessageKey(wellFormed).key()).isEqualTo(wellFormed);
    }

    static Stream<Localizable> exceptionsWithKeyOnly() {
        return Stream.of(
                new ResourceNotFoundException(SAMPLE), new ForbiddenException(SAMPLE),
                new UnauthorizedException(SAMPLE), new ResourceDuplicatedException(SAMPLE),
                new BusinessRuleViolationException(SAMPLE), new ServiceUnavailableException(SAMPLE),
                new LocalizedIllegalArgumentException(SAMPLE));
    }

    static Stream<Localizable> exceptionsWithArguments() {
        return Stream.of(
                new ResourceNotFoundException(SAMPLE, 5, "x"), new ForbiddenException(SAMPLE, 5, "x"),
                new UnauthorizedException(SAMPLE, 5, "x"), new ResourceDuplicatedException(SAMPLE, 5, "x"),
                new BusinessRuleViolationException(SAMPLE, 5, "x"), new ServiceUnavailableException(SAMPLE, 5, "x"),
                new LocalizedIllegalArgumentException(SAMPLE, 5, "x"));
    }

    @ParameterizedTest
    @MethodSource("exceptionsWithKeyOnly")
    @DisplayName("every localised exception carries its key and no arguments")
    void every_localised_exception_carries_its_key_and_no_arguments(Localizable error) {
        assertThat(error.messageKey()).isEqualTo(SAMPLE);
        assertThat(error.messageArgs()).isNotNull().isEmpty();
        assertThat(((Throwable) error).getMessage()).isEqualTo("k.sample");
    }

    @ParameterizedTest
    @MethodSource("exceptionsWithArguments")
    @DisplayName("every localised exception carries its key and arguments")
    void every_localised_exception_carries_its_key_and_arguments(Localizable error) {
        assertThat(error.messageKey()).isEqualTo(SAMPLE);
        assertThat(List.of(error.messageArgs())).containsExactly(5, "x");
    }

    @Test
    @DisplayName("LocalizedIllegalArgumentException is still an IllegalArgumentException")
    void localized_illegal_argument_exception_is_still_an_illegal_argument_exception() {
        assertThat(new LocalizedIllegalArgumentException(SAMPLE)).isInstanceOf(IllegalArgumentException.class);
    }

    private static MessageSource englishWithVietnameseOverlay() {
        StaticMessageSource english = new StaticMessageSource();
        english.addMessage(ONLY_ENGLISH.key(), ENGLISH, "English only");
        english.addMessage(WITH_ARGUMENT.key(), ENGLISH, "{0} is invalid");
        StaticMessageSource vietnamese = new StaticMessageSource();
        vietnamese.addMessage(WITH_ARGUMENT.key(), VIETNAMESE, "{0} kh\u00f4ng h\u1ee3p l\u1ec7");
        return new EnglishFallbackMessageSource(vietnamese, english);
    }

    private static final class EnglishFallbackMessageSource extends AbstractMessageSource {
        private final StaticMessageSource vietnamese;
        private final StaticMessageSource english;

        private EnglishFallbackMessageSource(StaticMessageSource vietnamese, StaticMessageSource english) {
            this.vietnamese = vietnamese;
            this.english = english;
            setAlwaysUseMessageFormat(true);
            setUseCodeAsDefaultMessage(false);
        }

        @Override
        protected MessageFormat resolveCode(String code, Locale locale) {
            MessageFormat inRequestedLanguage = VIETNAMESE.equals(locale) ? lookup(vietnamese, code, VIETNAMESE) : null;
            return inRequestedLanguage != null ? inRequestedLanguage : lookup(english, code, ENGLISH);
        }

        private MessageFormat lookup(StaticMessageSource source, String code, Locale locale) {
            String text = source.getMessage(code, null, null, locale);
            return text == null ? null : createMessageFormat(text, locale);
        }
    }
}
