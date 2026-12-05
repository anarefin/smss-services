package com.smss.chassis.auth;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.Problem;
import com.smss.chassis.tenant.TenantContext;
import com.smss.chassis.tenant.TenantResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs an authenticated request with the token's tenant as {@link TenantContext} (FR-PLT-010, §18.1:
 * the tenant comes from the token only). With a {@link TenantResolver} the tenant is checked in the
 * tenant directory first (unknown tenant: 403 {@code TENANT_UNKNOWN} problem+json); without one the
 * token's {@code mfi_id} is used as is. A caller without {@code mfi_id} (a platform service account)
 * runs without a tenant, so tenant-scoped queries return zero rows (FR-PLT-012).
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#08")
public class CallerContextFilter extends OncePerRequestFilter {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final TenantResolver resolver;

    /** Token tenant as is, without a directory check. */
    public CallerContextFilter() {
        this(null);
    }

    /** Token tenant checked with {@code resolver}; {@code null} means no directory check. */
    public CallerContextFilter(TenantResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<CallerIdentity> caller = CallerIdentities.current();
        if (caller.isEmpty() || caller.get().mfiId() == null) {
            chain.doFilter(request, response);
            return;
        }
        UUID mfiId;
        try {
            mfiId = resolver == null ? caller.get().mfiId() : resolver.resolve(caller.get()).mfiId();
        } catch (ApiProblemException e) {
            Problem p = e.problem();
            Problem withInstance = new Problem(p.type(), p.title(), p.status(), p.detail(), request.getRequestURI(),
                    p.code(), p.ruleKey(), p.ruleVersion());
            response.setStatus(p.status());
            response.setContentType(Problem.MEDIA_TYPE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getOutputStream().write(JSON.writeValueAsBytes(withInstance.toWireMap()));
            return;
        }
        try {
            TenantContext.runAs(mfiId, () -> {
                try {
                    chain.doFilter(request, response);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                } catch (ServletException e) {
                    throw new WrappedServletException(e);
                }
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        } catch (WrappedServletException e) {
            throw e.servletException;
        }
    }

    private static final class WrappedServletException extends RuntimeException {
        private final transient ServletException servletException;

        WrappedServletException(ServletException e) {
            super(e);
            this.servletException = e;
        }
    }
}
