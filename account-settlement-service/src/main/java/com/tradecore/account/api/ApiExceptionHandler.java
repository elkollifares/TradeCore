package com.tradecore.account.api;
import com.tradecore.common.api.Contracts.ApiError; import org.slf4j.MDC; import org.springframework.http.*; import org.springframework.web.bind.annotation.*; import java.time.Instant; import java.util.NoSuchElementException;
@RestControllerAdvice public class ApiExceptionHandler {
  @ExceptionHandler(NoSuchElementException.class)ResponseEntity<ApiError> missing(Exception e){return response(HttpStatus.NOT_FOUND,"NOT_FOUND",e.getMessage());}
  @ExceptionHandler(SecurityException.class)ResponseEntity<ApiError> forbidden(Exception e){return response(HttpStatus.FORBIDDEN,"FORBIDDEN",e.getMessage());}
  @ExceptionHandler({IllegalStateException.class,IllegalArgumentException.class})ResponseEntity<ApiError> conflict(Exception e){return response(HttpStatus.CONFLICT,"FINANCIAL_OPERATION_REJECTED",e.getMessage());}
  private ResponseEntity<ApiError> response(HttpStatus s,String c,String m){return ResponseEntity.status(s).body(new ApiError(c,m,MDC.get("correlationId"),Instant.now()));}
}
