package com.sep.vox.interfaces.shared.locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sep.vox.application.port.output.UserContextPort;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestLocaleResolverTests {

    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi");

    private UserContextPort userContextPort;
    private RequestLocaleResolver resolver;

    @BeforeEach
    void setUp() {
        userContextPort = mock(UserContextPort.class);
        resolver = new RequestLocaleResolver(userContextPort);
    }

    private MockHttpServletRequest requestWithHeader(String acceptLanguage) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (acceptLanguage != null) {
            request.addHeader("Accept-Language", acceptLanguage);
        }
        return request;
    }

    private void accountLanguageIs(String code) {
        when(userContextPort.findCurrentPreferredLanguage()).thenReturn(Optional.ofNullable(code));
    }

    @Test
    @DisplayName("account language wins over the Accept-Language header")
    void account_language_wins_over_the_header() {
        accountLanguageIs("vi");
        assertThat(resolver.resolveLocale(requestWithHeader("en"))).isEqualTo(VIETNAMESE);
        assertThat(resolver.resolveLocale(requestWithHeader(null))).isEqualTo(VIETNAMESE);

        accountLanguageIs("en");
        assertThat(resolver.resolveLocale(requestWithHeader("vi"))).isEqualTo(Locale.ENGLISH);
        assertThat(resolver.resolveLocale(requestWithHeader("fr"))).isEqualTo(Locale.ENGLISH);
    }

    @Test
    @DisplayName("without an account language the header decides")
    void without_an_account_language_the_header_decides() {
        accountLanguageIs(null);
        assertThat(resolver.resolveLocale(requestWithHeader("vi"))).isEqualTo(VIETNAMESE);
        assertThat(resolver.resolveLocale(requestWithHeader("en"))).isEqualTo(Locale.ENGLISH);
    }

    @Test
    @DisplayName("no usable language anywhere resolves to English without error")
    void no_usable_language_resolves_to_english() {
        accountLanguageIs(null);
        for (String header : new String[] {null, "fr", "*", ";;q=x,,"}) {
            assertThat(resolver.resolveLocale(requestWithHeader(header)))
                    .isEqualTo(SupportedLocales.DEFAULT);
        }
    }

    @Test
    @DisplayName("a stored value other than en or vi falls through to the header")
    void unsupported_stored_value_falls_through_to_the_header() {
        accountLanguageIs("fr");
        assertThat(resolver.resolveLocale(requestWithHeader("vi"))).isEqualTo(VIETNAMESE);
        assertThat(resolver.resolveLocale(requestWithHeader(null))).isEqualTo(Locale.ENGLISH);
    }

    @Test
    @DisplayName("the locale is not resolved until asked, and only once per request")
    void locale_is_resolved_lazily_and_once_per_request() {
        accountLanguageIs("vi");
        MockHttpServletRequest request = requestWithHeader("en");

        LocaleContext context = resolver.resolveLocaleContext(request);
        verify(userContextPort, never()).findCurrentPreferredLanguage();

        assertThat(context.getLocale()).isEqualTo(VIETNAMESE);
        assertThat(context.getLocale()).isEqualTo(VIETNAMESE);
        assertThat(resolver.resolveLocaleContext(request).getLocale()).isEqualTo(VIETNAMESE);
        verify(userContextPort, times(1)).findCurrentPreferredLanguage();
    }

    @Test
    @DisplayName("the resolver refuses to be set")
    void resolver_refuses_to_be_set() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> resolver.setLocale(request, response, Locale.ENGLISH))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> resolver.setLocaleContext(request, response, () -> Locale.ENGLISH))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
