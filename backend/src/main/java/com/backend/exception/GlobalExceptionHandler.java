package com.backend.exception;

import com.backend.dto.ApiError;
import com.backend.service.CollectionService;
import com.backend.service.GoalService;
import com.backend.service.SteamService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // Covers @Valid request bodies and @Valid query-param objects,
    // including values that could not be converted (e.g. an unknown enum).
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiError> handleBindException(BindException e) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        for (FieldError error : e.getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), fieldMessage(error));
        }

        e.getGlobalErrors().forEach(error ->
                fieldErrors.putIfAbsent(error.getObjectName(), error.getDefaultMessage()));

        return badRequest(new ApiError(
                HttpStatus.BAD_REQUEST.value(),
                "Request validation failed",
                fieldErrors));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiError> handleMethodValidation(
            HandlerMethodValidationException e) {

        Map<String, String> fieldErrors = new LinkedHashMap<>();

        e.getParameterValidationResults().forEach(result ->
                result.getResolvableErrors().forEach(error ->
                        fieldErrors.putIfAbsent(
                                result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage())));

        return badRequest(new ApiError(
                HttpStatus.BAD_REQUEST.value(),
                "Request validation failed",
                fieldErrors));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(
            MethodArgumentTypeMismatchException e) {

        return badRequest(new ApiError(
                HttpStatus.BAD_REQUEST.value(),
                "Invalid value '" + e.getValue() + "' for " + e.getName()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(
            HttpMessageNotReadableException e) {

        return badRequest(new ApiError(
                HttpStatus.BAD_REQUEST.value(),
                "Request body is missing or contains an invalid value"));
    }

    @ExceptionHandler(CollectionService.CollectionNotFoundException.class)
    public ResponseEntity<ApiError> handleCollectionNotFound(
            CollectionService.CollectionNotFoundException e) {

        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(HttpStatus.NOT_FOUND.value(), e.getMessage()));
    }

    @ExceptionHandler(GoalService.GoalNotFoundException.class)
    public ResponseEntity<ApiError> handleGoalNotFound(GoalService.GoalNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(HttpStatus.NOT_FOUND.value(), e.getMessage()));
    }

    @ExceptionHandler(SteamService.SteamApiException.class)
    public ResponseEntity<ApiError> handleSteamApi(SteamService.SteamApiException e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new ApiError(HttpStatus.BAD_GATEWAY.value(), e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArgument(
            IllegalArgumentException e) {

        return badRequest(new ApiError(
                HttpStatus.BAD_REQUEST.value(), e.getMessage()));
    }

    private ResponseEntity<ApiError> badRequest(ApiError error) {
        return ResponseEntity.badRequest().body(error);
    }

    private String fieldMessage(FieldError error) {
        // Conversion failures carry an unfriendly default message.
        if (error.isBindingFailure()) {
            return "Invalid value '" + error.getRejectedValue()
                    + "' for " + error.getField();
        }
        return error.getDefaultMessage();
    }
}
