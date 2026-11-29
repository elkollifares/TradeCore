package com.tradecore.api;

import jakarta.validation.ConstraintViolationException; import org.slf4j.MDC; import org.springframework.dao.*; import org.springframework.http.*; import org.springframework.security.authentication.BadCredentialsException; import org.springframework.web.bind.MethodArgumentNotValidException; import org.springframework.web.bind.annotation.*; import java.time.Instant;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(Exceptions.NotFound.class) ResponseEntity<ApiModels.ErrorResponse> notFound(RuntimeException e){return response(HttpStatus.NOT_FOUND,"NOT_FOUND",e.getMessage());}
  @ExceptionHandler(Exceptions.Forbidden.class) ResponseEntity<ApiModels.ErrorResponse> forbidden(RuntimeException e){return response(HttpStatus.FORBIDDEN,"FORBIDDEN",e.getMessage());}
  @ExceptionHandler({Exceptions.Conflict.class,DataIntegrityViolationException.class}) ResponseEntity<ApiModels.ErrorResponse> conflict(Exception e){return response(HttpStatus.CONFLICT,"CONFLICT","Request conflicts with current state");}
  @ExceptionHandler(Exceptions.Overloaded.class) ResponseEntity<ApiModels.ErrorResponse> overloaded(RuntimeException e){return response(HttpStatus.TOO_MANY_REQUESTS,"OVERLOADED",e.getMessage());}
  @ExceptionHandler(BadCredentialsException.class) ResponseEntity<ApiModels.ErrorResponse> credentials(Exception e){return response(HttpStatus.UNAUTHORIZED,"UNAUTHORIZED","Invalid credentials");}
  @ExceptionHandler({IllegalArgumentException.class,IllegalStateException.class,MethodArgumentNotValidException.class,ConstraintViolationException.class}) ResponseEntity<ApiModels.ErrorResponse> badRequest(Exception e){return response(HttpStatus.BAD_REQUEST,"INVALID_REQUEST",e instanceof MethodArgumentNotValidException?"Request validation failed":e.getMessage());}
  private ResponseEntity<ApiModels.ErrorResponse> response(HttpStatus status,String code,String message){return ResponseEntity.status(status).body(new ApiModels.ErrorResponse(code,message,MDC.get("correlationId"),Instant.now()));}
}
