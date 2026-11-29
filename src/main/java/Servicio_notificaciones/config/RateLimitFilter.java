package Servicio_notificaciones.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rate limiter en memoria (Token Bucket). Limita por llamador + grupo de endpoints.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private enum Grupo { ESCRITURA, LOTE, LECTURA }

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final MeterRegistry registry;
    private final Map<Grupo, Integer> limites;

    public RateLimitFilter(MeterRegistry registry, int escritura, int lote, int lectura) {
        this.registry = registry;
        this.limites = Map.of(Grupo.ESCRITURA, escritura, Grupo.LOTE, lote, Grupo.LECTURA, lectura);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri.startsWith("/actuator") || uri.equals("/error");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {

        Grupo grupo = grupoDe(req);
        String cliente = clienteDe(req);
        Bucket bucket = buckets.computeIfAbsent(cliente + ":" + grupo, k -> nuevoBucket(limites.get(grupo)));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            res.setHeader("X-RateLimit-Remaining", String.valueOf(probe.getRemainingTokens()));
            chain.doFilter(req, res);
            return;
        }

        // Etiqueta de baja cardinalidad: solo el grupo, nunca el cliente.
        Counter.builder("ratelimit.bloqueados")
                .description("Requests rechazadas con 429")
                .tag("grupo", grupo.name().toLowerCase())
                .register(registry)
                .increment();

        long espera = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
        log.warn("Rate limit excedido: cliente={} grupo={} reintentar en {}s", cliente, grupo, espera);

        res.setStatus(429);
        res.setHeader("Retry-After", String.valueOf(espera));
        res.setContentType("application/json");
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write("{\"error\":\"Demasiadas solicitudes. Reintente en " + espera + " segundos\"}");
    }

    private Grupo grupoDe(HttpServletRequest req) {
        if ("GET".equals(req.getMethod())) return Grupo.LECTURA;
        if (req.getRequestURI().endsWith("/lotes")) return Grupo.LOTE;
        return Grupo.ESCRITURA;
    }

    /** Usuario/servicio autenticado (sub del JWT); si no hay, IP de origen. */
    private String clienteDe(HttpServletRequest req) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            return "sub:" + auth.getName();
        }
        return "ip:" + req.getRemoteAddr();
    }

    private Bucket nuevoBucket(int porMinuto) {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(porMinuto)
                        .refillGreedy(porMinuto, Duration.ofMinutes(1))
                        .build())
                .build();
    }
}
