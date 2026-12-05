package com.sep.vox.interfaces.graphql.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Locale;
import java.util.UUID;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import com.sep.vox.application.exception.BusinessRuleViolationException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.UnauthorizedException;
import com.sep.vox.application.port.input.usecase.registration.ViewRegisterFormDetailsUseCase;
import com.sep.vox.application.port.input.usecase.registration.ViewRegisterFormsUseCase;
import com.sep.vox.domain.dto.RegisterFormDto;
import com.sep.vox.domain.model.registerform.RegisterFormStatus;
import com.sep.vox.domain.repository.RegisterFormDocumentRepository;
import com.sep.vox.interfaces.graphql.controller.GraphQLRegisterFormController;
import com.sep.vox.interfaces.graphql.dataloader.RegisterFormGraphQLDataLoaderConfig;
import com.sep.vox.support.GraphQLControllerTest;
import com.sep.vox.domain.message.AuthMessages;
import com.sep.vox.domain.message.CommonMessages;
import com.sep.vox.interfaces.shared.error.ErrorCode;
import com.sep.vox.interfaces.shared.locale.Messages;
import com.sep.vox.support.MessageTestSupport;

import graphql.GraphQLError;
import graphql.execution.ExecutionStepInfo;
import graphql.execution.ResultPath;
import graphql.language.Field;
import graphql.schema.DataFetchingEnvironment;

class GlobalExceptionResolverTests {

    private final Messages messages = new Messages(MessageTestSupport.realBundles());
    private final GlobalExceptionResolver resolver = new GlobalExceptionResolver(messages);
    private DataFetchingEnvironment environment;

    @BeforeEach
    void setUp() {
        environment = mock(DataFetchingEnvironment.class);
        ExecutionStepInfo stepInfo = mock(ExecutionStepInfo.class);
        when(stepInfo.getPath()).thenReturn(ResultPath.rootPath());
        when(environment.getExecutionStepInfo()).thenReturn(stepInfo);
        when(environment.getField()).thenReturn(Field.newField("field").build());
    }

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    private GraphQLError resolveIn(Locale locale, Throwable exception) {
        LocaleContextHolder.setLocale(locale);
        return resolver.resolveToSingleError(exception, environment);
    }

    @Test
    @DisplayName("business_rule_violation_answers_bad_request_with_localised_text_and_code")
    void business_rule_violation_answers_bad_request_with_localised_text_and_code() {
        MessageTestSupport.assertLocalised(locale -> {
            GraphQLError error = resolveIn(locale, new BusinessRuleViolationException(CommonMessages.ACCESS_DENIED));

            assertThat(error.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
            assertThat(error.getMessage()).isEqualTo(MessageTestSupport.text(CommonMessages.ACCESS_DENIED, locale));
            assertThat(error.getExtensions()).containsEntry("code", "BUSINESS_RULE_VIOLATION");
        });
    }

    @Test
    @DisplayName("resource_not_found_answers_not_found_in_the_request_language")
    void resource_not_found_answers_not_found_in_the_request_language() {
        MessageTestSupport.assertLocalised(locale -> {
            GraphQLError error = resolveIn(locale, new ResourceNotFoundException(CommonMessages.ACCESS_DENIED));

            assertThat(error.getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
            assertThat(error.getMessage()).isEqualTo(MessageTestSupport.text(CommonMessages.ACCESS_DENIED, locale));
        });
    }

    @Test
    @DisplayName("vietnamese_text_differs_from_english_text_for_the_same_error")
    void vietnamese_text_differs_from_english_text_for_the_same_error() {
        ResourceNotFoundException notFound = new ResourceNotFoundException(AuthMessages.USER_DISABLED);

        String english = resolveIn(MessageTestSupport.ENGLISH, notFound).getMessage();
        String vietnamese = resolveIn(MessageTestSupport.VIETNAMESE, notFound).getMessage();

        assertThat(english).isEqualTo("Invalid user status");
        assertThat(vietnamese).isEqualTo(MessageTestSupport.text(AuthMessages.USER_DISABLED, MessageTestSupport.VIETNAMESE));
        assertThat(vietnamese).isNotEqualTo(english);
    }

    @Test
    @DisplayName("internal_error_answers_the_generic_message_without_the_exception_text")
    void internal_error_answers_the_generic_message_without_the_exception_text() {
        MessageTestSupport.assertLocalised(locale -> {
            GraphQLError error = resolveIn(locale, new IllegalStateException("secret internal detail"));

            assertThat(error.getErrorType()).isEqualTo(ErrorType.INTERNAL_ERROR);
            assertThat(error.getMessage()).isEqualTo(MessageTestSupport.text(CommonMessages.INTERNAL, locale));
            assertThat(error.getMessage()).doesNotContain("secret internal detail");
        });
    }

    @Test
    @DisplayName("every_error_carries_the_matching_error_code_equal_in_both_languages")
    void every_error_carries_the_matching_error_code_equal_in_both_languages() {
        Map<Supplier<Throwable>, ErrorType> throwers = Map.of(
            () -> new ResourceNotFoundException(CommonMessages.ACCESS_DENIED), ErrorType.NOT_FOUND,
            () -> new ResourceDuplicatedException(CommonMessages.ACCESS_DENIED), ErrorType.BAD_REQUEST,
            () -> new BusinessRuleViolationException(CommonMessages.ACCESS_DENIED), ErrorType.BAD_REQUEST,
            () -> new UnauthorizedException(CommonMessages.ACCESS_DENIED), ErrorType.UNAUTHORIZED,
            () -> new ForbiddenException(CommonMessages.ACCESS_DENIED), ErrorType.FORBIDDEN,
            () -> new BadCredentialsException("x"), ErrorType.UNAUTHORIZED,
            () -> new IllegalStateException("boom"), ErrorType.INTERNAL_ERROR);

        throwers.forEach((thrower, expectedType) -> {
            Throwable exception = thrower.get();
            String expectedCode = ErrorCode.of(exception).name();
            MessageTestSupport.assertLocalised(locale -> {
                GraphQLError error = resolveIn(locale, exception);

                assertThat(error.getErrorType()).isEqualTo(expectedType);
                assertThat(error.getExtensions()).containsEntry("code", expectedCode);
            });
        });
    }

    @Test
    @DisplayName("access_denied_carries_its_error_code_in_both_languages")
    void access_denied_carries_its_error_code_in_both_languages() {
        MessageTestSupport.assertLocalised(locale -> {
            GraphQLError error = resolveIn(locale, new AccessDeniedException("denied"));

            assertThat(error.getExtensions()).containsEntry("code", ErrorCode.ACCESS_DENIED.name());
        });
    }

    @Nested
    @GraphQLControllerTest(GraphQLRegisterFormController.class)
    @Import(RegisterFormGraphQLDataLoaderConfig.class)
    class NestedDataLoaderFieldLanguage {

        private static final UUID FORM_ID = UUID.randomUUID();

        @Autowired
        private GraphQlTester graphQlTester;

        @MockitoBean
        private ViewRegisterFormsUseCase viewRegisterFormsUseCase;
        @MockitoBean
        private ViewRegisterFormDetailsUseCase viewRegisterFormDetailsUseCase;
        @MockitoBean
        private RegisterFormDocumentRepository registerFormDocumentRepository;

        @Test
        @WithMockUser(roles = "SYSTEM_ADMIN")
        @DisplayName("an_error_thrown_in_a_dataloader_batch_keeps_the_selected_language")
        void an_error_thrown_in_a_dataloader_batch_keeps_the_selected_language() {
            when(viewRegisterFormDetailsUseCase.execute(any())).thenReturn(registerForm());
            when(registerFormDocumentRepository.findByRegisterFormIdIn(any()))
                .thenThrow(new ResourceNotFoundException(AuthMessages.USER_DISABLED));

            MessageTestSupport.assertLocalised(locale -> {
                LocaleContextHolder.setLocale(locale);

                graphQlTester.document("{ registerForm(id: \"%s\") { documents { createdAt } } }".formatted(FORM_ID))
                    .execute()
                    .errors().satisfy(errors -> {
                        assertThat(errors).hasSize(1);
                        assertThat(errors.getFirst().getMessage())
                            .isEqualTo(MessageTestSupport.text(AuthMessages.USER_DISABLED, locale));
                        assertThat(errors.getFirst().getErrorType()).isEqualTo(ErrorType.NOT_FOUND);
                        assertThat(errors.getFirst().getExtensions()).containsEntry("code", ErrorCode.of(
                            new ResourceNotFoundException(AuthMessages.USER_DISABLED)).name());
                    });
            });
        }

        private RegisterFormDto registerForm() {
            return new RegisterFormDto(FORM_ID, null, "School", "school.example", null, null, null, "Full Name",
                null, null, null, null, null, null, null, 10, null, null, RegisterFormStatus.PENDING);
        }
    }
}
