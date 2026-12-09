package Servicio_notificaciones.controllers;

import Servicio_notificaciones.DTOs.request.LoteNotificacionRequestDTO;
import Servicio_notificaciones.DTOs.request.NotificacionRequestDTO;
import Servicio_notificaciones.DTOs.response.NotificacionResponse;
import Servicio_notificaciones.dominio.Notificacion;
import Servicio_notificaciones.service.NotificacionService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notificaciones")
public class NotificacionController {

    private final NotificacionService notificacionService;
    private final String internalSecretConfig;

    public NotificacionController(
            NotificacionService notificacionService,
            @Value("${notifications.internal-secret:${NOTIFICATIONS_INTERNAL_SECRET:}}") String internalSecretConfig
    ) {
        this.notificacionService = notificacionService;
        this.internalSecretConfig = internalSecretConfig;
    }

    @PostMapping
    public ResponseEntity<?> enviar(
            Authentication authentication,
            @RequestHeader(value = "X-Internal-Secret", required = false) String internalSecret,
            @Valid @RequestBody NotificacionRequestDTO request
    ) {
        boolean esUsuarioAutenticado = authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
        boolean esColaInternaValida = internalSecretConfig != null
                && !internalSecretConfig.isBlank()
                && internalSecretConfig.equals(internalSecret);

        if (!esUsuarioAutenticado && !esColaInternaValida) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Acceso no autorizado");
        }

        return ResponseEntity.ok(
                NotificacionResponse.from(notificacionService.enviar(request))
        );
    }

    @PostMapping("/testOpenEnvio")
    public ResponseEntity<NotificacionResponse> testOpenEnvio(
            @Valid @RequestBody NotificacionRequestDTO request
    ) {
        return ResponseEntity.ok(
                NotificacionResponse.from(notificacionService.enviar(request))
        );
    }

    @GetMapping("/testsMuerte")
    public ResponseEntity<String> mortis() {

        CompletableFuture.runAsync(() -> {
            try {
                TimeUnit.MILLISECONDS.sleep(200);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            System.exit(1);
        });

        return ResponseEntity.ok("Mortis");
    }

//    @GetMapping("tests/{pos}")
//    public ResponseEntity<NotificacionResponse> obtenerPorId(@PathVariable int pos) {
//        return ResponseEntity.ok(
//                NotificacionResponse.from(notificacionService.obtenerTodas().get(pos))
//        );
//    }

    @PostMapping("/lotes")
    public ResponseEntity<List<NotificacionResponse>> enviarLote(
            @Valid @RequestBody LoteNotificacionRequestDTO request
    ) {
        List<NotificacionResponse> response = notificacionService.enviarLote(request)
                .stream()
                .map(NotificacionResponse::from)
                .toList();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/tests")
    public ResponseEntity<List<Notificacion>> obtenerTodasTests() {
        List<Notificacion> response = notificacionService.obtenerTodas()
                .stream().toList();

        return ResponseEntity.ok(response);
    }

    @GetMapping
    public ResponseEntity<List<NotificacionResponse>> obtenerTodas() {
        List<NotificacionResponse> response = notificacionService.obtenerTodas()
                .stream()
                .map(NotificacionResponse::from)
                .toList();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<NotificacionResponse> obtenerPorId(@PathVariable UUID id) {
        return ResponseEntity.ok(
                NotificacionResponse.from(notificacionService.obtenerPorId(id))
        );
    }

}
