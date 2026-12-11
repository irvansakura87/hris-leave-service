package com.example.hris.exception;

import jakarta.validation.ConstraintViolationException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ResourceNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage(), Map.of());
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiError> handleBusiness(BusinessException exception) {
        return error(exception.getStatus(), exception.getMessage(), Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        Map<String, String> details = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(fieldError -> details.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage()));
        return error(HttpStatus.BAD_REQUEST, "Request validation failed", details);
    }

    @ExceptionHandler({ConstraintViolationException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> handleMalformedRequest(Exception exception) {
        return error(HttpStatus.BAD_REQUEST, "Request contains invalid values", Map.of());
    }

    /**
     * A query parameter whose value cannot be converted to the declared type, such as
     * {@code status=CANCELLED} or {@code fromDate=31-01-2027}. Spring's own resolver already answers
     * with HTTP 400, but with its default body; this reports the offending parameter and what it
     * expects in the standard error shape instead.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return error(HttpStatus.BAD_REQUEST, "Request contains invalid values",
                Map.of(exception.getName(), "must be " + expectationFor(exception.getRequiredType())));
    }

    /**
     * An unknown sort property. The leave listing whitelists its sort fields before querying, so this
     * covers the endpoints that let Spring Data resolve a {@code Pageable} directly, where an unknown
     * property would otherwise escape as HTTP 500.
     */
    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<ApiError> handleUnknownSortProperty(PropertyReferenceException exception) {
        return error(HttpStatus.BAD_REQUEST, "Request contains invalid values",
                Map.of("sort", "'" + exception.getPropertyName() + "' is not a sortable field"));
    }

    private static String expectationFor(Class<?> requiredType) {
        if (requiredType == null) {
            return "a valid value";
        }
        if (requiredType.isEnum()) {
            return "one of " + Arrays.stream(requiredType.getEnumConstants())
                    .map(String::valueOf)
                    .collect(Collectors.joining(", "));
        }
        if (requiredType == LocalDate.class) {
            return "a date in yyyy-MM-dd format";
        }
        if (requiredType == Integer.class || requiredType == Long.class
                || requiredType == Short.class || requiredType == Byte.class) {
            return "a whole number";
        }
        if (requiredType == Double.class || requiredType == Float.class) {
            return "a number";
        }
        return "a valid " + requiredType.getSimpleName();
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleConflict(DataIntegrityViolationException exception) {
        return error(HttpStatus.CONFLICT, "Request conflicts with existing data", Map.of());
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String message, Map<String, String> details) {
        return ResponseEntity.status(status)
                .body(new ApiError(LocalDateTime.now(), status.value(), message, details));
    }
}
