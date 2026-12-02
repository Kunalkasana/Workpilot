package com.workpilot.ticketservice.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        ApiError error = ApiError.from(
                HttpStatus.valueOf(status.value()),
                standardExceptionMessage(exception),
                requestPath(request)
        );
        return new ResponseEntity<>(error, headers, status);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
            fieldErrors.put(
                    fieldError.getField(),
                    fieldError.getDefaultMessage() == null
                            ? "Invalid value"
                            : fieldError.getDefaultMessage()
            );
        }

        ApiError error = ApiError.from(HttpStatus.BAD_REQUEST, "Validation failed", requestPath(request));
        error.setFieldErrors(fieldErrors);
        return new ResponseEntity<>(error, headers, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(WorkspaceContextRequiredException.class)
    public ResponseEntity<ApiError> handleWorkspaceContextRequired(
            WorkspaceContextRequiredException exception,
            HttpServletRequest request) {
        return response(HttpStatus.FORBIDDEN, exception.getMessage(), request);
    }

    @ExceptionHandler(TicketNotFoundException.class)
    public ResponseEntity<ApiError> handleTicketNotFound(
            TicketNotFoundException exception,
            HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler(InvalidQueryParameterException.class)
    public ResponseEntity<ApiError> handleInvalidQueryParameter(
            InvalidQueryParameterException exception,
            HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(InvalidAssigneeException.class)
    public ResponseEntity<ApiError> handleInvalidAssignee(
            InvalidAssigneeException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.BAD_REQUEST,
                "The assignee is not a member of this workspace",
                request
        );
    }

    @ExceptionHandler(MembershipCheckUnavailableException.class)
    public ResponseEntity<ApiError> handleMembershipCheckUnavailable(
            MembershipCheckUnavailableException exception,
            HttpServletRequest request) {
        Throwable cause = exception.getCause();
        logger.warn(
                "Membership check unavailable; cause type: {}, message: {}",
                cause == null ? "none" : cause.getClass().getName(),
                cause == null ? "none" : cause.getMessage()
        );
        return response(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Unable to verify the assignee right now. Please try again later.",
                request
        );
    }

    @ExceptionHandler(InvalidStatusTransitionException.class)
    public ResponseEntity<ApiError> handleInvalidStatusTransition(
            InvalidStatusTransitionException exception,
            HttpServletRequest request) {
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(InsufficientRoleException.class)
    public ResponseEntity<ApiError> handleInsufficientRole(
            InsufficientRoleException exception,
            HttpServletRequest request) {
        return response(HttpStatus.FORBIDDEN, exception.getMessage(), request);
    }

    @ExceptionHandler({StaleTicketVersionException.class, ObjectOptimisticLockingFailureException.class})
    public ResponseEntity<ApiError> handleStaleTicketVersion(
            RuntimeException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.CONFLICT,
                "The ticket was modified by someone else. Reload it and try again.",
                request
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(
            AccessDeniedException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.FORBIDDEN,
                "Your role is not allowed to perform this action",
                request
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrityViolation(
            DataIntegrityViolationException exception,
            HttpServletRequest request) {
        logger.warn("Data integrity violation: {}", exception.getClass().getSimpleName());
        return response(
                HttpStatus.CONFLICT,
                "The request conflicts with existing data",
                request
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpectedException(
            Exception exception,
            HttpServletRequest request) {
        logger.error("Unexpected exception while handling request", exception);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", request);
    }

    private ResponseEntity<ApiError> response(
            HttpStatus status,
            String message,
            HttpServletRequest request) {
        return ResponseEntity.status(status)
                .body(ApiError.from(status, message, request.getRequestURI()));
    }

    private String requestPath(WebRequest request) {
        return ((ServletWebRequest) request).getRequest().getRequestURI();
    }

    private String standardExceptionMessage(Exception exception) {
        if (exception instanceof HttpMessageNotReadableException) {
            return "Malformed or unreadable request body";
        }
        if (exception instanceof MethodArgumentTypeMismatchException mismatch) {
            return "Invalid value for parameter '" + mismatch.getName() + "'";
        }
        if (exception instanceof MissingServletRequestParameterException missingParameter) {
            return "Missing required parameter '" + missingParameter.getParameterName() + "'";
        }
        if (exception instanceof HttpRequestMethodNotSupportedException) {
            return "HTTP method is not supported";
        }
        if (exception instanceof HttpMediaTypeNotSupportedException) {
            return "Unsupported media type";
        }
        if (exception instanceof NoResourceFoundException || exception instanceof NoHandlerFoundException) {
            return "Resource not found";
        }
        return "Invalid request";
    }
}
