package com.sep.vox.interfaces.shared.error;

import java.time.format.DateTimeParseException;

import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.sep.vox.application.exception.BusinessRuleViolationException;
import com.sep.vox.application.exception.ForbiddenException;
import com.sep.vox.application.exception.ResourceDuplicatedException;
import com.sep.vox.application.exception.ResourceNotFoundException;
import com.sep.vox.application.exception.ServiceUnavailableException;
import com.sep.vox.application.exception.UnauthorizedException;

public enum ErrorCode {
    DUPLICATED, NOT_FOUND, ILLEGAL_ARGUMENT, BAD_REQUEST, UNAUTHORIZED, FORBIDDEN, INTERNAL_SERVER_ERROR,
    BUSINESS_RULE_VIOLATION, SERVICE_UNAVAILABLE, UNSUPPORTED_MEDIA_TYPE, BAD_CREDENTIALS, ACCESS_DENIED, USER_DISABLED;

    public static ErrorCode of(Throwable error) {
        return switch (error) {
            case ResourceDuplicatedException ignored -> DUPLICATED;
            case ResourceNotFoundException ignored -> NOT_FOUND;
            case IllegalArgumentException ignored -> ILLEGAL_ARGUMENT;
            case DateTimeParseException ignored -> ILLEGAL_ARGUMENT;
            case UnauthorizedException ignored -> UNAUTHORIZED;
            case ForbiddenException ignored -> FORBIDDEN;
            case BusinessRuleViolationException ignored -> BUSINESS_RULE_VIOLATION;
            case ServiceUnavailableException ignored -> SERVICE_UNAVAILABLE;
            case HttpMediaTypeNotSupportedException ignored -> UNSUPPORTED_MEDIA_TYPE;
            case DisabledException ignored -> USER_DISABLED;
            case AuthenticationException ignored -> BAD_CREDENTIALS;
            case AccessDeniedException ignored -> ACCESS_DENIED;
            case null, default -> badRequestOrInternal(error);
        };
    }

    private static ErrorCode badRequestOrInternal(Throwable error) {
        boolean malformedRequest = error instanceof MethodArgumentNotValidException
            || error instanceof HttpMessageNotReadableException
            || error instanceof MethodArgumentTypeMismatchException
            || error instanceof MissingServletRequestParameterException
            || error instanceof HandlerMethodValidationException;
        return malformedRequest ? BAD_REQUEST : INTERNAL_SERVER_ERROR;
    }
}
