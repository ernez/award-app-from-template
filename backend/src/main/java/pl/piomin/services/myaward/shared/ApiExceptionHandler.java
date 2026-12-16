package pl.piomin.services.myaward.shared;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import pl.piomin.services.myaward.shared.api.model.FieldError;
import pl.piomin.services.myaward.shared.api.model.FieldError.CodeEnum;

/**
 * Every error is an RFC 9457 Problem Details body. Field errors go into {@code errors}, with the fixed code
 * vocabulary of the contract ({@link CodeEnum}); the catch-all never returns the exception message.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** A failed constraint, independent of which exception type carried it. */
    private record Violation(String field, String constraint, Object rejectedValue, String message) {
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Violation> violations = ex.getFieldErrors().stream()
                .map(e -> new Violation(e.getField(), e.getCode(), e.getRejectedValue(), e.getDefaultMessage()))
                .toList();
        ex.getBody().setProperty("errors", toFieldErrors(violations));
        return super.handleMethodArgumentNotValid(ex, headers, status, request);
    }

    /** A query parameter that is not of the declared type (for example {@code size=abc}). */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = createProblemDetail(ex, status, "Invalid request parameter.", null, null, request);
        problem.setProperty("errors", List.of(new FieldError(CodeEnum.INVALID, "has the wrong type")
                .field(ex.getPropertyName())));
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** Constraints on generated interface methods (query parameters) raised through the validation proxy. */
    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        List<Violation> violations = new ArrayList<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            violations.add(new Violation(fieldName(violation.getPropertyPath()),
                    violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName(),
                    violation.getInvalidValue(), violation.getMessage()));
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request.");
        problem.setProperty("errors", toFieldErrors(violations));
        return problem;
    }

    /** Security exceptions belong to the security filter chain (401 and 403 without a body), not to this advice. */
    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    void rethrowSecurityException(RuntimeException ex) {
        throw ex;
    }

    /** 500 for anything not handled above; the cause is logged, never returned to the client. */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error");
    }

    private static String fieldName(Path path) {
        String last = null;
        for (Path.Node node : path) {
            last = node.getName();
        }
        return last;
    }

    /**
     * One entry per field and code. An empty required text breaks {@code @NotNull} or {@code @Size(min = 1)}:
     * both are reported as {@code required}, never as {@code invalid}.
     */
    private static List<FieldError> toFieldErrors(List<Violation> violations) {
        Map<String, FieldError> unique = new LinkedHashMap<>();
        for (Violation violation : violations) {
            CodeEnum code = code(violation);
            unique.putIfAbsent(violation.field() + "|" + code,
                    new FieldError(code, violation.message()).field(violation.field()));
        }
        return List.copyOf(unique.values());
    }

    private static CodeEnum code(Violation violation) {
        String constraint = violation.constraint() == null ? "" : violation.constraint();
        return switch (constraint) {
            case "NotNull", "NotBlank" -> CodeEnum.REQUIRED;
            case "Email" -> CodeEnum.EMAIL;
            case "Past" -> CodeEnum.PAST;
            case "Size" -> violation.rejectedValue() instanceof CharSequence text && text.isEmpty()
                    ? CodeEnum.REQUIRED : CodeEnum.INVALID;
            default -> CodeEnum.INVALID;
        };
    }
}
