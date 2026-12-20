package ma.copro.ratelimit;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limite le nombre de requetes par adresse IP sur les routes /api.
 * Derriere Nginx, l'adresse reelle est lue dans X-Real-IP puis X-Forwarded-For.
 * Les fichiers statiques ne passent pas par /api et ne sont pas limites.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    static final String LOGIN_PATH = "/api/auth/login";
    private static final long CLEANUP_INTERVAL_MS = 60_000;

    private final RateLimitProperties properties;
    private final ConcurrentHashMap<String, WindowState> windows = new ConcurrentHashMap<>();
    private volatile long lastCleanup = System.currentTimeMillis();

    public RateLimitFilter(RateLimitProperties properties) {
        validate(properties.auth(), "auth");
        validate(properties.general(), "general");
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!properties.enabled() || !path.startsWith("/api/") || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        boolean login = "POST".equalsIgnoreCase(request.getMethod()) && LOGIN_PATH.equals(path);
        RateLimitProperties.Limit limit = login ? properties.auth() : properties.general();
        String key = (login ? "auth:" : "api:") + clientIp(request);
        long now = System.currentTimeMillis();
        cleanupIfNeeded(now);

        WindowState state = windows.compute(key, (ignored, existing) -> {
            if (existing == null || now >= existing.expiresAt()) {
                return new WindowState(now, now + limit.windowSeconds() * 1000L, 1);
            }
            return new WindowState(existing.startedAt(), existing.expiresAt(), existing.count() + 1);
        });

        if (state.count() > limit.maxRequests()) {
            long retryAfterSeconds = Math.max(1, (state.expiresAt() - now + 999) / 1000);
            writeTooManyRequests(response, login, retryAfterSeconds);
            return;
        }
        chain.doFilter(request, response);
    }

    private void cleanupIfNeeded(long now) {
        if (now - lastCleanup < CLEANUP_INTERVAL_MS) {
            return;
        }
        lastCleanup = now;
        windows.entrySet().removeIf(entry -> now >= entry.getValue().expiresAt());
    }

    private static void writeTooManyRequests(HttpServletResponse response, boolean login, long retryAfterSeconds)
            throws IOException {
        String message = login
                ? "Trop de tentatives de connexion. Reessayez dans " + retryAfterSeconds + " secondes."
                : "Trop de requetes. Reessayez dans " + retryAfterSeconds + " secondes.";
        response.setStatus(429);
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.getWriter().write("{\"error\":\"" + message + "\"}");
    }

    private static String clientIp(HttpServletRequest request) {
        String realIp = sanitizeIp(request.getHeader("X-Real-IP"));
        if (realIp != null) {
            return realIp;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null) {
            int comma = forwarded.indexOf(',');
            String first = sanitizeIp(comma == -1 ? forwarded : forwarded.substring(0, comma));
            if (first != null) {
                return first;
            }
        }
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? "inconnu" : remote;
    }

    private static String sanitizeIp(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            boolean allowed = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')
                    || c == '.' || c == ':' || c == '%';
            if (!allowed) {
                return null;
            }
        }
        return trimmed;
    }

    private static void validate(RateLimitProperties.Limit limit, String name) {
        if (limit == null || limit.maxRequests() <= 0 || limit.windowSeconds() <= 0) {
            throw new IllegalStateException("Configuration rate-limit invalide pour " + name);
        }
    }

    private record WindowState(long startedAt, long expiresAt, int count) {
    }
}
