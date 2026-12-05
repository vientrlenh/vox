package com.sep.vox.interfaces.grpc.locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.sep.vox.infrastructure.security.CustomUserDetails;
import com.sep.vox.interfaces.shared.locale.SupportedLocales;

import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCall.Listener;
import io.grpc.ServerCallHandler;

class GrpcLocaleServerInterceptorTests {

    private static final Locale SENTINEL = Locale.GERMAN;

    private final GrpcLocaleServerInterceptor interceptor = new GrpcLocaleServerInterceptor();
    private final ServerCall<String, String> call = mock();

    @BeforeEach
    void putSentinelLocaleOnTheThread() {
        LocaleContextHolder.setLocale(SENTINEL);
    }

    @AfterEach
    void clearThreadState() {
        LocaleContextHolder.resetLocaleContext();
        SecurityContextHolder.clearContext();
    }

    private static Metadata metadataWith(String acceptLanguage) {
        Metadata metadata = new Metadata();
        if (acceptLanguage != null) {
            metadata.put(GrpcLocaleServerInterceptor.LANGUAGE_KEY, acceptLanguage);
        }
        return metadata;
    }

    private static final class LocaleRecordingHandler implements ServerCallHandler<String, String> {
        final List<Locale> seenInStartCall = new ArrayList<>();
        final List<Locale> seenInListenerCallbacks = new ArrayList<>();

        @Override
        public Listener<String> startCall(ServerCall<String, String> call, Metadata headers) {
            seenInStartCall.add(LocaleContextHolder.getLocale());
            return new Listener<>() {
                @Override
                public void onMessage(String message) {
                    seenInListenerCallbacks.add(LocaleContextHolder.getLocale());
                }

                @Override
                public void onHalfClose() {
                    seenInListenerCallbacks.add(LocaleContextHolder.getLocale());
                }

                @Override
                public void onComplete() {
                    seenInListenerCallbacks.add(LocaleContextHolder.getLocale());
                }
            };
        }
    }

    private LocaleRecordingHandler runWholeCall(String acceptLanguage) {
        LocaleRecordingHandler handler = new LocaleRecordingHandler();
        Listener<String> listener = interceptor.interceptCall(call, metadataWith(acceptLanguage), handler);
        listener.onMessage("request");
        listener.onHalfClose();
        listener.onComplete();
        return handler;
    }

    @ParameterizedTest
    @CsvSource({"vi,vi", "vi-VN,vi", "en,en", "en-US,en", "'vi;q=0.5, en;q=0.9',en"})
    @DisplayName("a supported accept-language value sets the call locale during the whole call")
    void supported_accept_language_sets_the_call_locale_during_the_whole_call(String header, String expected) {
        LocaleRecordingHandler handler = runWholeCall(header);

        assertThat(handler.seenInStartCall).containsExactly(Locale.forLanguageTag(expected));
        assertThat(handler.seenInListenerCallbacks).hasSize(3).containsOnly(Locale.forLanguageTag(expected));
    }

    @ParameterizedTest
    @CsvSource(value = {"<absent>", "fr", "xx-", "'*'", "'   '"}, ignoreLeadingAndTrailingWhitespace = false)
    @DisplayName("an absent, unsupported, wildcard or malformed accept-language gives English without error")
    void unusable_accept_language_gives_english(String header) {
        String metadataValue = "<absent>".equals(header) ? null : header;

        LocaleRecordingHandler handler = runWholeCall(metadataValue);

        assertThat(handler.seenInStartCall).containsExactly(SupportedLocales.DEFAULT);
        assertThat(handler.seenInListenerCallbacks).hasSize(3).containsOnly(SupportedLocales.DEFAULT);
    }

    @Test
    @DisplayName("the account language of the principal is ignored and only the metadata decides")
    void account_language_is_ignored_and_only_the_metadata_decides() {
        authenticateAccountWithLanguage("vi");
        assertThat(runWholeCall(null).seenInStartCall).containsExactly(SupportedLocales.ENGLISH);
        assertThat(runWholeCall("en").seenInStartCall).containsExactly(SupportedLocales.ENGLISH);

        authenticateAccountWithLanguage("en");
        assertThat(runWholeCall("vi").seenInStartCall).containsExactly(SupportedLocales.VIETNAMESE);
    }

    @Test
    @DisplayName("the previous locale is restored after the call and does not leak into the next call")
    void previous_locale_is_restored_after_the_call_and_does_not_leak_into_the_next_call() {
        LocaleRecordingHandler first = runWholeCall("vi");
        assertThat(first.seenInStartCall).containsExactly(SupportedLocales.VIETNAMESE);
        assertThat(LocaleContextHolder.getLocale()).isEqualTo(SENTINEL);

        LocaleRecordingHandler second = runWholeCall(null);
        assertThat(second.seenInStartCall).containsExactly(SupportedLocales.ENGLISH);
        assertThat(second.seenInListenerCallbacks).containsOnly(SupportedLocales.ENGLISH);
        assertThat(LocaleContextHolder.getLocale()).isEqualTo(SENTINEL);
    }

    @Test
    @DisplayName("the previous locale is restored when the handler fails")
    void previous_locale_is_restored_when_the_handler_fails() {
        ServerCallHandler<String, String> failing = (serverCall, headers) -> {
            throw new IllegalStateException("handler failed");
        };

        try {
            interceptor.interceptCall(call, metadataWith("vi"), failing);
        } catch (IllegalStateException expected) {
            // the failure must not leave the call locale behind
        }

        assertThat(LocaleContextHolder.getLocale()).isEqualTo(SENTINEL);
    }

    private static void authenticateAccountWithLanguage(String code) {
        CustomUserDetails account = CustomUserDetails.builder()
                .id(UUID.randomUUID())
                .email("caller@example.com")
                .preferredLanguage(code)
                .authorities(List.of())
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(account, null, account.getAuthorities()));
    }
}
