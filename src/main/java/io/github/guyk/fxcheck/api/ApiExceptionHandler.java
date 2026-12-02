package io.github.guyk.fxcheck.api;

import io.github.guyk.fxcheck.domain.DomainException;
import io.github.guyk.fxcheck.domain.InvalidCurrencyPairException;
import io.github.guyk.fxcheck.domain.InvalidReferenceRateException;
import io.github.guyk.fxcheck.domain.ReferenceRatesUnavailableException;
import io.github.guyk.fxcheck.domain.UnknownCurrencyException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every error response from the API. Bodies are RFC 9457 problem details. Upstream messages, stack
 * traces and class names are not copied in.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  static final String INVALID_REQUEST = "The request is not valid";
  static final String UNREADABLE_BODY = "The request body could not be read";
  static final String RATES_UNAVAILABLE = "Reference rates are unavailable";
  static final String FAILED = "The request could not be completed";

  /**
   * The exception message and its cause can hold the upstream payload, so neither is written to the
   * body.
   */
  @ExceptionHandler(ReferenceRatesUnavailableException.class)
  ResponseEntity<Object> ratesUnavailable(
      ReferenceRatesUnavailableException unused, HttpServletRequest request) {
    return respond(problem(HttpStatus.BAD_GATEWAY, RATES_UNAVAILABLE, request.getRequestURI()));
  }

  @ExceptionHandler(DomainException.class)
  ResponseEntity<Object> domainFailure(DomainException ex, HttpServletRequest request) {
    return switch (ex) {
      case InvalidReferenceRateException unused ->
          respond(problem(HttpStatus.BAD_GATEWAY, RATES_UNAVAILABLE, request.getRequestURI()));
      case InvalidCurrencyPairException invalid ->
          respond(problem(HttpStatus.BAD_REQUEST, clientDetail(invalid), request.getRequestURI()));
      case UnknownCurrencyException unknown ->
          respond(problem(HttpStatus.BAD_REQUEST, clientDetail(unknown), request.getRequestURI()));
    };
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Object> unexpected(Exception unused, HttpServletRequest request) {
    return respond(problem(HttpStatus.INTERNAL_SERVER_ERROR, FAILED, request.getRequestURI()));
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return invalid(ex.getBindingResult(), request);
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return respond(problem(HttpStatus.BAD_REQUEST, UNREADABLE_BODY, path(request)));
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
    HttpStatus resolved = HttpStatus.resolve(status.value());
    HttpStatus httpStatus = resolved == null ? HttpStatus.INTERNAL_SERVER_ERROR : resolved;
    String detail =
        switch (httpStatus) {
          case NOT_FOUND -> "No endpoint matches this request";
          case METHOD_NOT_ALLOWED -> "The HTTP method is not supported";
          case BAD_REQUEST -> INVALID_REQUEST;
          default -> FAILED;
        };
    return respond(problem(httpStatus, detail, path(request)), headers);
  }

  private ResponseEntity<Object> invalid(BindingResult binding, WebRequest request) {
    ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, INVALID_REQUEST, path(request));
    problem.setProperty("errors", violations(binding));
    return respond(problem);
  }

  private static List<FieldViolation> violations(BindingResult binding) {
    List<FieldViolation> errors = new ArrayList<>();
    for (FieldError error : binding.getFieldErrors()) {
      errors.add(new FieldViolation(error.getField(), text(error.getDefaultMessage())));
    }
    return List.copyOf(errors);
  }

  private static String text(String message) {
    if (message == null || message.isBlank()) {
      return INVALID_REQUEST;
    }
    return message;
  }

  private static String clientDetail(DomainException ex) {
    String message = ex.getMessage();
    if (message == null
        || message.isBlank()
        || message.indexOf('\n') >= 0
        || message.indexOf('\r') >= 0
        || message.contains("Exception")
        || message.contains("java.")
        || message.contains("org.")) {
      return INVALID_REQUEST;
    }
    return message;
  }

  private static ProblemDetail problem(HttpStatus status, String detail, String path) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setTitle(status.getReasonPhrase());
    problem.setType(URI.create("about:blank"));
    if (path != null) {
      problem.setInstance(URI.create(path));
    }
    return problem;
  }

  private static String path(WebRequest request) {
    if (request instanceof ServletWebRequest servlet) {
      return servlet.getRequest().getRequestURI();
    }
    return null;
  }

  private static ResponseEntity<Object> respond(ProblemDetail problem) {
    return respond(problem, HttpHeaders.EMPTY);
  }

  /**
   * Keeps framework headers such as {@code Allow} on 405 and {@code Accept} on 415, then sets the
   * problem content type.
   */
  private static ResponseEntity<Object> respond(ProblemDetail problem, HttpHeaders headers) {
    HttpHeaders responseHeaders = HttpHeaders.copyOf(headers);
    responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
    return ResponseEntity.status(problem.getStatus()).headers(responseHeaders).body(problem);
  }
}
