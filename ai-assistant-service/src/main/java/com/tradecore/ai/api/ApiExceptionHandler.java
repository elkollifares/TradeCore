package com.tradecore.ai.api;

import com.tradecore.ai.api.AssistantExceptions.AssistantUnavailableException;
import com.tradecore.ai.api.AssistantExceptions.InvalidToolInputException;
import com.tradecore.ai.api.AssistantExceptions.RateLimitExceededException;
import com.tradecore.ai.api.AssistantExceptions.UnauthorizedDataAccessException;
import com.tradecore.ai.api.AssistantExceptions.UnsafePromptException;
import com.tradecore.common.api.Contracts.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.UUID;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler({MethodArgumentNotValidException.class, UnsafePromptException.class,
      InvalidToolInputException.class})
  ResponseEntity<ApiError> badRequest(Exception exception) {
    return error(HttpStatus.BAD_REQUEST, "INVALID_AI_REQUEST", exception.getMessage());
  }

  @ExceptionHandler(UnauthorizedDataAccessException.class)
  ResponseEntity<ApiError> forbidden(UnauthorizedDataAccessException exception) {
    return error(HttpStatus.FORBIDDEN, "AI_DATA_ACCESS_DENIED", exception.getMessage());
  }

  @ExceptionHandler(RateLimitExceededException.class)
  ResponseEntity<ApiError> rateLimited(RateLimitExceededException exception) {
    return error(HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMITED", exception.getMessage());
  }

  @ExceptionHandler(AssistantUnavailableException.class)
  ResponseEntity<ApiError> unavailable(AssistantUnavailableException exception) {
    return error(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE", exception.getMessage());
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> unexpected(Exception exception) {
    return error(HttpStatus.INTERNAL_SERVER_ERROR, "AI_INTERNAL_ERROR",
        "The assistant could not complete the request");
  }

  private static ResponseEntity<ApiError> error(HttpStatus status, String code, String message) {
    String correlationId = UUID.randomUUID().toString();
    return ResponseEntity.status(status)
        .body(new ApiError(code, message, correlationId, Instant.now()));
  }
}
