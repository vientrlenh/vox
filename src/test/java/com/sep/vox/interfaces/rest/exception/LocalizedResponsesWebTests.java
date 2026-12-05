package com.sep.vox.interfaces.rest.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.usecase.auth.GoogleTokenLoginUseCase;
import com.sep.vox.application.port.input.usecase.auth.LoginUseCase;
import com.sep.vox.application.port.input.usecase.auth.LogoutUseCase;
import com.sep.vox.application.port.input.usecase.auth.RefreshUseCase;
import com.sep.vox.application.port.input.usecase.auth.ResetPasswordUseCase;
import com.sep.vox.application.port.input.usecase.auth.SendResetPasswordOtpUseCase;
import com.sep.vox.application.port.input.usecase.auth.SetUpPasswordUseCase;
import com.sep.vox.application.port.input.usecase.registration.RegisterBySelfDeclaredUseCase;
import com.sep.vox.application.port.input.usecase.registration.RegisterFromSchoolDirectoryUseCase;
import com.sep.vox.application.port.input.usecase.registration.VerifyRegisterFormOtpUseCase;
import com.sep.vox.application.port.input.usecase.user.UpdatePreferredLanguageUseCase;
import com.sep.vox.application.port.input.usecase.user.ViewProfileUseCase;
import com.sep.vox.application.port.output.AuthTokenPort;
import com.sep.vox.domain.message.AuthMessages;
import com.sep.vox.domain.message.CommonMessages;
import com.sep.vox.domain.message.MessageKey;
import com.sep.vox.domain.model.user.UserStatus;
import com.sep.vox.infrastructure.filter.JwtAuthenticationFilter;
import com.sep.vox.infrastructure.security.CustomUserDetails;
import com.sep.vox.infrastructure.security.SecurityContextProvider;
import com.sep.vox.interfaces.rest.controller.RestAuthController;
import com.sep.vox.interfaces.rest.controller.RestProfileController;
import com.sep.vox.interfaces.shared.HttpCookieProvider;
import com.sep.vox.interfaces.shared.locale.RequestLocaleResolver;
import com.sep.vox.support.MessageTestSupport;
import com.sep.vox.support.RestControllerTest;

/**
 * The language precedence (account, then header, then English) through the real
 * {@link JwtAuthenticationFilter}, the real {@link SecurityContextProvider} and the real
 * {@link RequestLocaleResolver}; only the token port, the user lookup and the use cases are mocks.
 */
@RestControllerTest({ RestProfileController.class, RestAuthController.class })
@Import({ LocalizedResponsesWebTests.RealJwtChainConfiguration.class, RequestLocaleResolver.class,
    SecurityContextProvider.class })
class LocalizedResponsesWebTests {

    private static final String PROFILE_URI = "/api/v1/profile";
    private static final String LANGUAGE_URI = "/api/v1/profile/preferred-language";
    private static final String LOGIN_URI = "/api/v1/auth/login";
    private static final String LOGIN_JSON = """
        {"login": "new@vox.test", "password": "wrong-password",
         "device": {"deviceId": "device-1", "deviceName": "Chrome on Windows", "platform": "WEB"}}""";
    private static final MessageKey FAILING_KEY = CommonMessages.ACCESS_DENIED;
    private static final String NOT_FOUND = "NOT_FOUND";

    private static final String VI_TOKEN = "Bearer token-vi";
    private static final String EN_TOKEN = "Bearer token-en";
    private static final String NULL_TOKEN = "Bearer token-null";

    private static final Map<String, String> ACCOUNT_LANGUAGE_BY_EMAIL = new ConcurrentHashMap<>();

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AuthTokenPort authTokenPort;
    @MockitoBean
    private UserDetailsService userDetailsService;
    @MockitoBean
    private ViewProfileUseCase viewProfileUseCase;
    @MockitoBean
    private UpdatePreferredLanguageUseCase updatePreferredLanguageUseCase;
    @MockitoBean
    private LoginUseCase loginUseCase;

    @MockitoBean
    private HttpCookieProvider httpCookieProvider;
    @MockitoBean
    private RefreshUseCase refreshUseCase;
    @MockitoBean
    private LogoutUseCase logoutUseCase;
    @MockitoBean
    private SendResetPasswordOtpUseCase sendResetPasswordOtpUseCase;
    @MockitoBean
    private ResetPasswordUseCase resetPasswordUseCase;
    @MockitoBean
    private RegisterFromSchoolDirectoryUseCase registerFromSchoolDirectoryUseCase;
    @MockitoBean
    private RegisterBySelfDeclaredUseCase registerBySelfDeclaredUseCase;
    @MockitoBean
    private SetUpPasswordUseCase setUpPasswordUseCase;
    @MockitoBean
    private VerifyRegisterFormOtpUseCase verifyRegisterFormOtpUseCase;
    @MockitoBean
    private GoogleTokenLoginUseCase googleTokenLoginUseCase;

    @BeforeEach
    void signInThreeUsersAndFailEveryProfileRead() {
        ACCOUNT_LANGUAGE_BY_EMAIL.clear();
        ACCOUNT_LANGUAGE_BY_EMAIL.put("en@vox.test", "en");
        ACCOUNT_LANGUAGE_BY_EMAIL.put("vi@vox.test", "vi");
        when(authTokenPort.getEmailFromToken("token-vi")).thenReturn("vi@vox.test");
        when(authTokenPort.getEmailFromToken("token-en")).thenReturn("en@vox.test");
        when(authTokenPort.getEmailFromToken("token-null")).thenReturn("null@vox.test");
        when(userDetailsService.loadUserByUsername(any())).thenAnswer(call -> activeUser(call.getArgument(0)));
        when(viewProfileUseCase.execute(null)).thenThrow(new ResourceNotFoundException(FAILING_KEY));
    }

    private static CustomUserDetails activeUser(String email) {
        return CustomUserDetails.builder()
            .id(UUID.randomUUID())
            .email(email)
            .status(UserStatus.ACTIVE)
            .preferredLanguage(ACCOUNT_LANGUAGE_BY_EMAIL.get(email))
            .authorities(List.of(new SimpleGrantedAuthority("ROLE_STUDENT")))
            .build();
    }

    private MvcTestResult readProfile(String authorization, String acceptLanguage) {
        var request = mvc.get().uri(PROFILE_URI);
        if (authorization != null) {
            request = request.header("Authorization", authorization);
        }
        if (acceptLanguage != null) {
            request = request.header("Accept-Language", acceptLanguage);
        }
        return request.exchange();
    }

    private static String text(Locale locale) {
        return MessageTestSupport.text(FAILING_KEY, locale);
    }

    private static void assertNotFoundWith(MvcTestResult result, String expectedMessage) {
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.error").isEqualTo(NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.message").isEqualTo(expectedMessage);
    }

    @Test
    @DisplayName("TC-0050 a vi account without a header gets Vietnamese")
    void vi_account_without_header_is_vietnamese() {
        assertNotFoundWith(readProfile(VI_TOKEN, null), text(MessageTestSupport.VIETNAMESE));
    }

    @Test
    @DisplayName("TC-0050 an en account wins over a vi header")
    void en_account_beats_vi_header() {
        assertNotFoundWith(readProfile(EN_TOKEN, "vi"), text(MessageTestSupport.ENGLISH));
    }

    @Test
    @DisplayName("TC-0050 a null account language follows the vi header")
    void null_account_follows_vi_header() {
        assertNotFoundWith(readProfile(NULL_TOKEN, "vi"), text(MessageTestSupport.VIETNAMESE));
    }

    @Test
    @DisplayName("TC-0050 a null account language without a header gets English")
    void null_account_without_header_is_english() {
        assertNotFoundWith(readProfile(NULL_TOKEN, null), text(MessageTestSupport.ENGLISH));
    }

    @Test
    @DisplayName("TC-0050 an anonymous caller of a public route with a vi header gets Vietnamese")
    void anonymous_public_route_follows_vi_header() {
        when(loginUseCase.execute(any())).thenThrow(new ResourceNotFoundException(FAILING_KEY));

        MvcTestResult result = mvc.post().uri(LOGIN_URI).contentType(MediaType.APPLICATION_JSON)
            .header("Accept-Language", "vi").content(LOGIN_JSON).exchange();

        assertNotFoundWith(result, text(MessageTestSupport.VIETNAMESE));
    }

    @Test
    @DisplayName("TC-0051 no Accept-Language and no account language gives the English text")
    void legacy_client_without_language_gets_english_text() {
        MvcTestResult result = readProfile(NULL_TOKEN, null);

        assertNotFoundWith(result, "Access permission is invalid");
    }

    @Test
    @DisplayName("TC-0036 a first sign in with a null account language follows the header and writes nothing")
    void first_sign_in_with_wrong_password_follows_header_and_saves_no_language() {
        when(loginUseCase.execute(any())).thenThrow(new UnauthorizedException(AuthMessages.CREDENTIALS_INVALID));

        MvcTestResult result = mvc.post().uri(LOGIN_URI).contentType(MediaType.APPLICATION_JSON)
            .header("Accept-Language", "vi").content(LOGIN_JSON).exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result).bodyJson().extractingPath("$.error").isEqualTo("UNAUTHORIZED");
        assertThat(result).bodyJson().extractingPath("$.message")
            .isEqualTo(MessageTestSupport.text(AuthMessages.CREDENTIALS_INVALID, MessageTestSupport.VIETNAMESE));
        verify(updatePreferredLanguageUseCase, never()).execute(any());
    }

    @Test
    @DisplayName("TC-0039 a language saved through the account endpoint applies from the next request")
    void saved_language_applies_from_the_next_request_without_signing_in_again() {
        when(updatePreferredLanguageUseCase.execute(any())).thenAnswer(call -> {
            String saved = call.<com.sep.vox.application.port.input.command.user.UpdatePreferredLanguageCommand>
                getArgument(0).preferredLanguage().code();
            ACCOUNT_LANGUAGE_BY_EMAIL.put("null@vox.test", saved);
            return null;
        });

        assertNotFoundWith(readProfile(NULL_TOKEN, null), text(MessageTestSupport.ENGLISH));
        savePreferredLanguage("vi");
        assertNotFoundWith(readProfile(NULL_TOKEN, null), text(MessageTestSupport.VIETNAMESE));
        savePreferredLanguage("en");
        assertNotFoundWith(readProfile(NULL_TOKEN, null), text(MessageTestSupport.ENGLISH));
    }

    private void savePreferredLanguage(String code) {
        MvcTestResult saved = mvc.patch().uri(LANGUAGE_URI).header("Authorization", NULL_TOKEN)
            .contentType(MediaType.APPLICATION_JSON).content("{\"preferredLanguage\":\"" + code + "\"}").exchange();
        assertThat(saved).hasStatusOk();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RealJwtChainConfiguration {

        @Bean
        @Order(Ordered.HIGHEST_PRECEDENCE)
        SecurityFilterChain realJwtFilterChain(HttpSecurity http, AuthTokenPort authTokenPort,
                UserDetailsService userDetailsService) {
            http
                .securityMatcher("/api/v1/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new JwtAuthenticationFilter(authTokenPort, userDetailsService),
                    BasicAuthenticationFilter.class)
                .authorizeHttpRequests(requests -> requests
                    .requestMatchers("/api/v1/auth/**").permitAll()
                    .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                    .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
            return http.build();
        }
    }
}
