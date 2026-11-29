package Servicio_notificaciones.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            MeterRegistry registry,
            @Value("${ratelimit.escritura.por-minuto:120}") int escritura,
            @Value("${ratelimit.lote.por-minuto:10}") int lote,
            @Value("${ratelimit.lectura.por-minuto:120}") int lectura
    ) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/error").permitAll()
                        // health (incluye /liveness y /readiness), info y prometheus sin token.
                        // prometheus solo existe en el perfil "metrics" (puerto 9091 interno);
                        // en prod no esta expuesto, asi que responde 404.
                        .requestMatchers(EndpointRequest.to("health", "info", "prometheus")).permitAll()
                        .anyRequest().authenticated() // Exige token para cualquier otro endpoint
                )
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                // Despues de BearerTokenAuthenticationFilter: ya se conoce al llamador (sub del JWT).
                // Se crea con "new" (no es un @Bean) para que Spring no lo registre dos veces.
                .addFilterAfter(new RateLimitFilter(registry, escritura, lote, lectura),
                        BearerTokenAuthenticationFilter.class);

        return http.build();
    }
}
