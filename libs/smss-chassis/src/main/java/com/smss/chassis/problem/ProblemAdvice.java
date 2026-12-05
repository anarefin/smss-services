package com.smss.chassis.problem;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

/**
 * Base for a service's {@code @RestControllerAdvice}: every error leaves as RFC 9457
 * {@code application/problem+json} with a stable {@code code}, a title and detail in the caller's
 * language (Accept-Language: English by default, Kiswahili for {@code sw}) and, when a rule blocked
 * the request, {@code rule_key} and {@code rule_version} (§18.1). A service writes:
 * <pre>{@code
 * @RestControllerAdvice
 * public class ApiExceptionHandler extends ProblemAdvice { }
 * }</pre>
 * and throws {@link ApiProblemException} from its {@code @Service} classes. Framework errors map by
 * HTTP status (400 VALIDATION_FAILED, 404 NOT_FOUND, 405 METHOD_NOT_ALLOWED, ...), a lost JPA
 * {@code @Version} race to 409 VERSION_CONFLICT, and anything unexpected to 500 INTERNAL_ERROR.
 * Bodies never contain exception messages, stack traces, SQL or schema names: details come only from
 * the message catalogue or from an explicit {@link Problem#detail()}; the cause is logged server side.
 * Spring Security exceptions are rethrown so the security filter chain answers them.
 */
@Api(stability = Stability.INCUBATING, since = "0.2.0", ticket = "smss-chassis#03")
public abstract class ProblemAdvice {

    private static final Log LOG = LogFactory.getLog(ProblemAdvice.class);
    private static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;

    private final ProblemMessages messages;

    /** Chassis catalogue only. */
    protected ProblemAdvice() {
        this(new ProblemMessages());
    }

    /** With the service's own message bundles ({@code new ProblemMessages("problem-messages")}). */
    protected ProblemAdvice(ProblemMessages messages) {
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @ExceptionHandler(ApiProblemException.class)
    public ResponseEntity<Map<String, Object>> handleApiProblem(ApiProblemException ex, HttpServletRequest request) {
        if (ex.problem().status() >= 500) {
            LOG.error("Request failed with " + ex.problem().code(), ex);
        }
        return render(ex.problem(), request, null, ex.detailArgs());
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<Map<String, Object>> handleBind(BindException ex, HttpServletRequest request) {
        List<Map<String, String>> errors = new ArrayList<>();
        for (ObjectError e : ex.getBindingResult().getAllErrors()) {
            String field = e instanceof FieldError fe ? fe.getField() : e.getObjectName();
            errors.add(fieldError(field, e.getCode()));
        }
        return render(validationFailed(), request, errors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException ex,
                                                                         HttpServletRequest request) {
        List<Map<String, String>> errors = new ArrayList<>();
        if (ex.getConstraintViolations() != null) {
            for (ConstraintViolation<?> v : ex.getConstraintViolations()) {
                errors.add(fieldError(String.valueOf(v.getPropertyPath()),
                        v.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName()));
            }
        }
        return render(validationFailed(), request, errors);
    }

    @ExceptionHandler({HandlerMethodValidationException.class, HttpMessageNotReadableException.class,
            TypeMismatchException.class})
    public ResponseEntity<Map<String, Object>> handleUnreadable(Exception ex, HttpServletRequest request) {
        LOG.debug("Invalid request: " + ex.getMessage());
        return render(validationFailed(), request, null);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, Object>> handleOptimisticLock(OptimisticLockingFailureException ex,
                                                                    HttpServletRequest request) {
        LOG.debug("Optimistic lock conflict: " + ex.getMessage());
        return render(problem(409, ProblemCodes.VERSION_CONFLICT), request, null);
    }

    /** Framework errors ({@link ErrorResponse}) by status; everything else is 500 INTERNAL_ERROR. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleOther(Exception ex, HttpServletRequest request) throws Exception {
        if (ex.getClass().getName().startsWith("org.springframework.security.")) {
            throw ex;
        }
        if (ex instanceof ErrorResponse er) {
            int status = er.getStatusCode().value();
            if (status >= 500) {
                LOG.error("Request failed", ex);
            } else {
                LOG.debug("Request rejected: " + ex.getMessage());
            }
            ResponseEntity<Map<String, Object>> rendered = render(problem(status, codeForStatus(status)), request, null);
            HttpHeaders headers = new HttpHeaders();
            headers.putAll(rendered.getHeaders());
            er.getHeaders().forEach((name, values) -> {
                if (!HttpHeaders.CONTENT_TYPE.equalsIgnoreCase(name)) {
                    headers.put(name, values);
                }
            });
            return new ResponseEntity<>(rendered.getBody(), headers, rendered.getStatusCode());
        }
        LOG.error("Unexpected error", ex);
        return render(problem(500, ProblemCodes.INTERNAL_ERROR), request, null);
    }

    /**
     * Renders {@code problem} as problem+json: missing title and detail come from the catalogue in the
     * caller's language, {@code instance} defaults to the request path. Use it from a subclass's own
     * {@code @ExceptionHandler} methods.
     *
     * @param errors optional per-field errors ({@code field}, {@code code}); never rejected values
     */
    protected ResponseEntity<Map<String, Object>> render(Problem problem, HttpServletRequest request,
                                                         List<Map<String, String>> errors, Object... detailArgs) {
        Problem withInstance = problem.instance() != null ? problem
                : new Problem(problem.type(), problem.title(), problem.status(), problem.detail(),
                        request.getRequestURI(), problem.code(), problem.ruleKey(), problem.ruleVersion());
        Problem complete = messages.complete(withInstance, callerLocale(request), detailArgs);
        Map<String, Object> body = new LinkedHashMap<>(complete.toWireMap());
        if (errors != null && !errors.isEmpty()) {
            body.put("errors", List.copyOf(errors));
        }
        return ResponseEntity.status(complete.status()).contentType(PROBLEM_JSON).body(body);
    }

    /** Caller's language from Accept-Language; override to take it from the user's profile. */
    protected Locale callerLocale(HttpServletRequest request) {
        if (request.getHeader(HttpHeaders.ACCEPT_LANGUAGE) == null) {
            return ProblemMessages.ENGLISH;
        }
        return ProblemMessages.select(Collections.list(request.getLocales()));
    }

    /** Stable code for a framework error status. */
    protected String codeForStatus(int status) {
        return switch (status) {
            case 400 -> ProblemCodes.VALIDATION_FAILED;
            case 401 -> ProblemCodes.UNAUTHENTICATED;
            case 403 -> ProblemCodes.FORBIDDEN;
            case 404 -> ProblemCodes.NOT_FOUND;
            case 405 -> ProblemCodes.METHOD_NOT_ALLOWED;
            case 406 -> ProblemCodes.NOT_ACCEPTABLE;
            case 412 -> ProblemCodes.VERSION_CONFLICT;
            case 415 -> ProblemCodes.UNSUPPORTED_MEDIA_TYPE;
            case 428 -> ProblemCodes.IF_MATCH_REQUIRED;
            case 429 -> ProblemCodes.RATE_LIMITED;
            default -> status >= 500 ? ProblemCodes.INTERNAL_ERROR : ProblemCodes.REQUEST_REJECTED;
        };
    }

    private static Problem validationFailed() {
        return problem(400, ProblemCodes.VALIDATION_FAILED);
    }

    private static Problem problem(int status, String code) {
        return new Problem(null, null, status, null, null, code, null, null);
    }

    private static Map<String, String> fieldError(String field, String code) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("field", field);
        m.put("code", code == null ? ProblemCodes.VALIDATION_FAILED : code);
        return m;
    }
}
