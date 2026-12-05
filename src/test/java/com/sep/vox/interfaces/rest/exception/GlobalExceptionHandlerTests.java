package com.sep.vox.interfaces.rest.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;

import com.sep.vox.application.exception.BusinessRuleViolationException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ServiceUnavailableException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.domain.message.AuthMessages;
import com.sep.vox.domain.message.CommonMessages;
import com.sep.vox.domain.message.LocalizedIllegalArgumentException;
import com.sep.vox.domain.message.MessageKey;
import com.sep.vox.infrastructure.config.MessageValidationConfig;
import com.sep.vox.interfaces.shared.error.ErrorCode;
import com.sep.vox.interfaces.shared.locale.Messages;
import com.sep.vox.support.MessageTestSupport;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.port.input.usecase.scoringrule.CreateSchoolScoringRuleUseCase;
import com.sep.vox.application.port.input.usecase.scoringrule.CreateSystemScoringRuleUseCase;
import com.sep.vox.application.port.input.usecase.scoringrule.DeleteSchoolScoringRuleUseCase;
import com.sep.vox.application.port.input.usecase.scoringrule.DeleteSystemScoringRuleUseCase;
import com.sep.vox.interfaces.rest.controller.RestScoringRuleController;
import com.sep.vox.interfaces.rest.dto.response.ErrorResponse;
import com.sep.vox.interfaces.rest.dto.response.ValidationErrorResponse;
import com.sep.vox.support.RestControllerTest;

/**
 * Malformed-request answers of {@link GlobalExceptionHandler}, driven through
 * {@code RestScoringRuleController} because its request already uses enums and a primitive.
 */
@RestControllerTest(RestScoringRuleController.class)
@WithMockUser(roles = "SYSTEM_ADMIN")
@Import({ GlobalExceptionHandlerTests.LocalisationConfig.class, GlobalExceptionHandlerTests.ProbeController.class })
class GlobalExceptionHandlerTests {

    private static final String RULE_URI = "/api/v1/assessment-policies/system/%s/scoring-rules";
    private static final String RULE_JSON = """
        {"code":"%s","name":"N","conditionType":"%s","conditionParams":{},"actionType":"CAP_FINAL_SCORE",
         "actionParams":{},"priority":%s,"severity":"INFO","stopProcessing":false,"isActive":true}""";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private CreateSystemScoringRuleUseCase createSystemScoringRuleUseCase;
    @MockitoBean
    private CreateSchoolScoringRuleUseCase createSchoolScoringRuleUseCase;
    @MockitoBean
    private DeleteSystemScoringRuleUseCase deleteSystemScoringRuleUseCase;
    @MockitoBean
    private DeleteSchoolScoringRuleUseCase deleteSchoolScoringRuleUseCase;

    private MvcTestResult postRule(String policyId, String contentType, String body) {
        return mvc.post().uri(RULE_URI.formatted(policyId)).contentType(contentType).content(body).exchange();
    }

    private MvcTestResult postRuleJson(String body) {
        return postRule(UUID.randomUUID().toString(), MediaType.APPLICATION_JSON_VALUE, body);
    }

    @Test
    void brokenJsonAnswers400WithoutFrameworkText() {
        MvcTestResult result = postRuleJson("{not json");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.error").isEqualTo("BAD_REQUEST");
        assertThat(result).bodyText().doesNotContain("com.sep").doesNotContain("Exception");
    }

    @Test
    void unknownEnumConstantAnswers400NamingFieldAndAcceptedValues() {
        MvcTestResult result = postRuleJson(RULE_JSON.formatted("C", "NOPE", 1));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.conditionType").asString()
            .contains("DURATION_LESS_THAN");
        assertThat(result).bodyText().doesNotContain("com.sep");
    }

    @Test
    void enumConstantInLowerCaseBindsInJsonBody() {
        MvcTestResult result = postRuleJson(RULE_JSON.formatted("C", "duration_less_than", 1));

        assertThat(result).hasStatus(HttpStatus.OK);
    }

    @Test
    void wrongTypedValueAnswers400NamingField() {
        MvcTestResult result = postRuleJson(RULE_JSON.formatted("C", "DURATION_LESS_THAN", "\"abc\""));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.priority").isNotNull();
    }

    @Test
    void nonUuidPathValueAnswers400NamingParameter() {
        String body = RULE_JSON.formatted("C", "DURATION_LESS_THAN", 1);

        MvcTestResult result = postRule("not-a-uuid", MediaType.APPLICATION_JSON_VALUE, body);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.policyId").isNotNull();
    }

    @Test
    void wrongContentTypeAnswers415() {
        MvcTestResult result = postRule(UUID.randomUUID().toString(), MediaType.TEXT_PLAIN_VALUE, "x");

        assertThat(result).hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        assertThat(result).bodyJson().extractingPath("$.error").isEqualTo("UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void twoInvalidFieldsAreBothReportedByFieldName() {
        MvcTestResult result = postRuleJson(RULE_JSON.formatted("", "DURATION_LESS_THAN", 0));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.code").isNotNull();
        assertThat(result).bodyJson().extractingPath("$.errors.priority").isNotNull();
    }

    @Test
    void missingRequestParameterAnswers400NamingParameter() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(new Messages(MessageTestSupport.realBundles()));

        ResponseEntity<ValidationErrorResponse> response = handler.handleMissingParameter(
            new MissingServletRequestParameterException("assessmentId", "UUID"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().errors()).containsOnlyKeys("assessmentId");
    }

    @Test
    void unsupportedMediaTypeListsAcceptedTypes() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(new Messages(MessageTestSupport.realBundles()));

        ResponseEntity<ErrorResponse> response = handler.handleUnsupportedMediaType(
            new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        assertThat(response.getBody().message()).contains("application/json");
        assertThat(handlerResponseText(MessageTestSupport.VIETNAMESE)).contains("application/json");
    }

    private String handlerResponseText(java.util.Locale locale) {
        org.springframework.context.i18n.LocaleContextHolder.setLocale(locale);
        try {
            return new GlobalExceptionHandler(new Messages(MessageTestSupport.realBundles()))
                .handleUnsupportedMediaType(new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN,
                    List.of(MediaType.APPLICATION_JSON))).getBody().message();
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext();
        }
    }

    @Test
    void resourceNotFoundAnswers404WithNotFoundCode() {
        doThrow(new ResourceNotFoundException(SAMPLE_KEY)).when(deleteSystemScoringRuleUseCase).execute(any());

        assertEveryLanguageAnswers(HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    @Test
    void resourceDuplicatedAnswers409WithDuplicatedCode() {
        doThrow(new ResourceDuplicatedException(SAMPLE_KEY)).when(deleteSystemScoringRuleUseCase).execute(any());

        assertEveryLanguageAnswers(HttpStatus.CONFLICT, "DUPLICATED");
    }

    @Test
    void businessRuleViolationAnswers422WithBusinessRuleViolationCode() {
        doThrow(new BusinessRuleViolationException(SAMPLE_KEY)).when(deleteSystemScoringRuleUseCase).execute(any());

        assertEveryLanguageAnswers(HttpStatus.UNPROCESSABLE_CONTENT, "BUSINESS_RULE_VIOLATION");
    }

    @Test
    void illegalStateExceptionAnswers500InternalServerErrorWithoutItsMessage() {
        doThrow(new IllegalStateException("secret internal detail")).when(deleteSystemScoringRuleUseCase).execute(any());

        MvcTestResult result = deleteSystemRule();

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result).bodyJson().extractingPath("$.error").isEqualTo("INTERNAL_SERVER_ERROR");
        assertThat(result).bodyText().doesNotContain("secret internal detail");
    }

    @Test
    void illegalArgumentExceptionAnswers400WithIllegalArgumentCode() {
        doThrow(new LocalizedIllegalArgumentException(SAMPLE_KEY)).when(deleteSystemScoringRuleUseCase).execute(any());

        assertEveryLanguageAnswers(HttpStatus.BAD_REQUEST, "ILLEGAL_ARGUMENT");
    }

    private void assertEveryLanguageAnswers(HttpStatus status, String code) {
        MessageTestSupport.assertLocalised(locale -> {
            MvcTestResult result = deleteRuleIn(locale.toLanguageTag());

            assertThat(result).hasStatus(status);
            assertThat(result).bodyJson().extractingPath("$.error").isEqualTo(code);
            assertThat(result).bodyJson().extractingPath("$.message")
                .isEqualTo(MessageTestSupport.text(SAMPLE_KEY, locale));
        });
    }

    private MvcTestResult deleteSystemRule() {
        return mvc.delete().uri(RULE_URI.formatted(UUID.randomUUID()) + "/" + UUID.randomUUID()).exchange();
    }

    private static final MessageKey SAMPLE_KEY = CommonMessages.ACCESS_DENIED;
    private static final String PROBE_URI = "/api/v1/localisation-probe";

    private record MappedCase(String label, Supplier<Throwable> thrower, HttpStatus status, ErrorCode code) {
    }

    private static List<MappedCase> mappedCases() {
        return List.of(
            new MappedCase("duplicated", () -> new ResourceDuplicatedException(SAMPLE_KEY), HttpStatus.CONFLICT,
                ErrorCode.DUPLICATED),
            new MappedCase("not found", () -> new ResourceNotFoundException(SAMPLE_KEY), HttpStatus.NOT_FOUND,
                ErrorCode.NOT_FOUND),
            new MappedCase("illegal argument", () -> new LocalizedIllegalArgumentException(SAMPLE_KEY),
                HttpStatus.BAD_REQUEST, ErrorCode.ILLEGAL_ARGUMENT),
            new MappedCase("unauthorized", () -> new UnauthorizedException(SAMPLE_KEY), HttpStatus.UNAUTHORIZED,
                ErrorCode.UNAUTHORIZED),
            new MappedCase("forbidden", () -> new ForbiddenException(SAMPLE_KEY), HttpStatus.FORBIDDEN,
                ErrorCode.FORBIDDEN),
            new MappedCase("business rule", () -> new BusinessRuleViolationException(SAMPLE_KEY),
                HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.BUSINESS_RULE_VIOLATION),
            new MappedCase("service unavailable", () -> new ServiceUnavailableException(SAMPLE_KEY),
                HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE),
            new MappedCase("bad credentials", () -> new BadCredentialsException("x"), HttpStatus.UNAUTHORIZED,
                ErrorCode.BAD_CREDENTIALS),
            new MappedCase("access denied", () -> new AccessDeniedException("x"), HttpStatus.FORBIDDEN,
                ErrorCode.ACCESS_DENIED),
            new MappedCase("disabled", () -> new DisabledException("x"), HttpStatus.UNAUTHORIZED,
                ErrorCode.USER_DISABLED),
            new MappedCase("generic", () -> new IllegalStateException("x"), HttpStatus.INTERNAL_SERVER_ERROR,
                ErrorCode.INTERNAL_SERVER_ERROR));
    }

    private MvcTestResult deleteRuleIn(String languageTag) {
        return mvc.delete().uri(RULE_URI.formatted(UUID.randomUUID()) + "/" + UUID.randomUUID())
            .header("Accept-Language", languageTag).exchange();
    }

    private MvcTestResult probe(String languageTag, String query, MediaType type, String body) {
        return mvc.post().uri(PROBE_URI + query).header("Accept-Language", languageTag).contentType(type)
            .content(body).exchange();
    }

    @Test
    void everyMappedExceptionKeepsStatusAndCodeAndDiffersOnlyInMessageBetweenLanguages() {
        for (MappedCase mapped : mappedCases()) {
            doThrow(mapped.thrower().get()).when(deleteSystemScoringRuleUseCase).execute(any());

            MvcTestResult english = deleteRuleIn("en");
            MvcTestResult vietnamese = deleteRuleIn("vi");

            assertThat(english).as(mapped.label()).hasStatus(mapped.status());
            assertThat(vietnamese).as(mapped.label()).hasStatus(mapped.status());
            assertThat(english).bodyJson().extractingPath("$.error").isEqualTo(mapped.code().name());
            assertThat(vietnamese).bodyJson().extractingPath("$.error").isEqualTo(mapped.code().name());
            assertDifferentMessages(english, vietnamese, mapped.label());
        }
    }

    private static void assertDifferentMessages(MvcTestResult english, MvcTestResult vietnamese, String label) {
        String englishMessage = messageOf(english);
        String vietnameseMessage = messageOf(vietnamese);
        assertThat(vietnameseMessage).as(label).isNotEqualTo(englishMessage);
    }

    private static String messageOf(MvcTestResult result) {
        try {
            return new tools.jackson.databind.json.JsonMapper()
                .readTree(result.getResponse().getContentAsString()).get("message").asString();
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void disabledAccountGetsItsReasonInTheChosenLanguage() {
        doThrow(new DisabledException("x")).when(deleteSystemScoringRuleUseCase).execute(any());

        MessageTestSupport.assertLocalised(locale -> {
            MvcTestResult result = deleteRuleIn(locale.toLanguageTag());

            assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
            assertThat(result).bodyJson().extractingPath("$.error").isEqualTo("USER_DISABLED");
            assertThat(result).bodyJson().extractingPath("$.message")
                .isEqualTo(MessageTestSupport.text(AuthMessages.USER_DISABLED, locale));
        });
    }

    @Test
    void validationFailureGivesOneLocalisedTextPerInvalidField() {
        String body = "{\"code\":\"\",\"name\":\"ok\"}";

        MessageTestSupport.assertLocalised(locale -> {
            MvcTestResult result = probe(locale.toLanguageTag(), "", MediaType.APPLICATION_JSON, body);

            assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(result).bodyJson().extractingPath("$.message").isEqualTo("BAD_REQUEST");
            assertThat(result).bodyJson().extractingPath("$.errors.code")
                .isEqualTo(probeText("validation.probe.code.required", locale));
        });
    }

    @Test
    void constraintLimitIsFilledInVietnameseAtMaxPlusOneAndAbsentAtMax() {
        MvcTestResult tooLong = probe("vi", "", MediaType.APPLICATION_JSON, probeBody("x".repeat(101)));
        MvcTestResult atMax = probe("vi", "", MediaType.APPLICATION_JSON, probeBody("x".repeat(100)));

        assertThat(tooLong).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(tooLong).bodyJson().extractingPath("$.errors.name").asString().contains("100")
            .contains("k\u00fd t\u1ef1");
        assertThat(atMax).hasStatus(HttpStatus.OK);
    }

    private static String probeBody(String name) {
        return "{\"code\":\"c\",\"name\":\"" + name + "\"}";
    }

    private static String probeText(String key, Locale locale) {
        return locale.equals(MessageTestSupport.VIETNAMESE) ? VIETNAMESE_PROBE.get(key) : ENGLISH_PROBE.get(key);
    }

    private static final java.util.Map<String, String> ENGLISH_PROBE = java.util.Map.of(
        "validation.probe.code.required", "Code is required");
    private static final java.util.Map<String, String> VIETNAMESE_PROBE = java.util.Map.of(
        "validation.probe.code.required", "M\u00e3 l\u00e0 b\u1eaft bu\u1ed9c");

    @Test
    void frameworkExceptionsUseTheVietnameseBundleTextForTheirKey() {
        MvcTestResult media = probe("vi", "", MediaType.TEXT_PLAIN, "x");
        MvcTestResult broken = probe("vi", "", MediaType.APPLICATION_JSON, "{not json");
        MvcTestResult mismatch = mvc.get().uri(PROBE_URI + "/not-a-number").header("Accept-Language", "vi").exchange();
        MvcTestResult missing = mvc.get().uri(PROBE_URI + "/required").header("Accept-Language", "vi").exchange();

        String mediaTextBeforeTypes = MessageTestSupport
            .text(CommonMessages.UNSUPPORTED_MEDIA_TYPE, MessageTestSupport.VIETNAMESE, "");
        assertThat(media).bodyJson().extractingPath("$.message").asString()
            .startsWith(mediaTextBeforeTypes).contains("application/json");
        assertThat(broken).bodyJson().extractingPath("$.message")
            .isEqualTo(MessageTestSupport.text(CommonMessages.BODY_NOT_JSON, MessageTestSupport.VIETNAMESE));
        assertThat(mismatch).bodyJson().extractingPath("$.errors.count")
            .isEqualTo(MessageTestSupport.text(CommonMessages.VALUE_FORMAT_MISMATCH, MessageTestSupport.VIETNAMESE));
        assertThat(missing).bodyJson().extractingPath("$.errors.token")
            .isEqualTo(MessageTestSupport.text(CommonMessages.PARAMETER_REQUIRED, MessageTestSupport.VIETNAMESE));
    }

    @Test
    void errorCodeSetIsPinned() {
        assertThat(java.util.Arrays.stream(ErrorCode.values()).map(Enum::name)).containsExactly(
            "DUPLICATED", "NOT_FOUND", "ILLEGAL_ARGUMENT", "BAD_REQUEST", "UNAUTHORIZED", "FORBIDDEN",
            "INTERNAL_SERVER_ERROR", "BUSINESS_RULE_VIOLATION", "SERVICE_UNAVAILABLE", "UNSUPPORTED_MEDIA_TYPE",
            "BAD_CREDENTIALS", "ACCESS_DENIED", "USER_DISABLED");
    }

    record ProbeRequest(
        @NotBlank(message = "{validation.probe.code.required}") String code,
        @Size(max = 100, message = "{validation.probe.name.size}") String name) {
    }

    @RestController
    @RequestMapping(PROBE_URI)
    static class ProbeController {
        @PostMapping
        String accept(@Valid @RequestBody ProbeRequest request) {
            return "ok";
        }

        @org.springframework.web.bind.annotation.GetMapping("/{count}")
        String byCount(@org.springframework.web.bind.annotation.PathVariable("count") int count) {
            return "ok";
        }

        @org.springframework.web.bind.annotation.GetMapping("/required")
        String required(@RequestParam("token") String token) {
            return "ok";
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import({ Messages.class, MessageValidationConfig.class })
    static class LocalisationConfig {
        @Bean
        @org.springframework.context.annotation.Primary
        MessageSource probeMessageSource() {
            StaticMessageSource source = new StaticMessageSource();
            source.setParentMessageSource(MessageTestSupport.realBundles());
            source.setAlwaysUseMessageFormat(true);
            source.addMessage("validation.probe.code.required", Locale.ENGLISH, ENGLISH_PROBE
                .get("validation.probe.code.required"));
            source.addMessage("validation.probe.code.required", MessageTestSupport.VIETNAMESE, VIETNAMESE_PROBE
                .get("validation.probe.code.required"));
            source.addMessage("validation.probe.name.size", Locale.ENGLISH, "Name is at most '{'max'}' characters");
            source.addMessage("validation.probe.name.size", MessageTestSupport.VIETNAMESE,
                "T\u00ean t\u1ed1i \u0111a '{'max'}' k\u00fd t\u1ef1");
            return source;
        }
    }
}
