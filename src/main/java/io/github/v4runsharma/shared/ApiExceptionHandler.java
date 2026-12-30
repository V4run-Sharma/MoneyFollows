package io.github.v4runsharma.shared;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns exceptions into RFC 9457 problem responses that carry a stable {@code code}. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handleDomain(DomainException ex) {
    ResponseEntity.BodyBuilder response = problem(ex.code());
    if (ex.retryAfter() != null) {
      // Rounded up, so that a client never comes back too early
      long seconds = ex.retryAfter().plusSeconds(1).minusNanos(1).toSeconds();
      response.header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, seconds)));
    }
    return response.body(body(ex.code()));
  }

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handleLockTimeout(PessimisticLockingFailureException ex) {
    log.warn("Gave up waiting for a database lock", ex);
    return problem(ErrorCode.BUSY)
        .header(HttpHeaders.RETRY_AFTER, "1")
        .body(body(ErrorCode.BUSY));
  }

  /** Spring Security must handle these itself, or a 401 or 403 would become a 500. */
  @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
  void passToSpringSecurity(RuntimeException ex) {
    throw ex;
  }

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
    log.error("Unexpected error", ex);
    return problem(ErrorCode.INTERNAL_ERROR).body(body(ErrorCode.INTERNAL_ERROR));
  }

  /** Adds our code to the bad-request errors that Spring MVC raises. */
  @Override
  protected @Nullable ResponseEntity<Object> createResponseEntity(@Nullable Object body,
      HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    if (body instanceof ProblemDetail detail && status.isSameCodeAs(HttpStatus.BAD_REQUEST)) {
      detail.setProperty("code", ErrorCode.VALIDATION_FAILED.name());
    }
    return super.createResponseEntity(body, headers, status, request);
  }

  private static ResponseEntity.BodyBuilder problem(ErrorCode code) {
    return ResponseEntity.status(code.status());
  }

  private static ProblemDetail body(ErrorCode code) {
    ProblemDetail detail = ProblemDetail.forStatusAndDetail(code.status(), code.message());
    detail.setProperty("code", code.name());
    return detail;
  }

}
