package Servicio_notificaciones.service;

import Servicio_notificaciones.DTOs.request.DestinatarioRequestDTO;
import Servicio_notificaciones.DTOs.request.LoteNotificacionRequestDTO;
import Servicio_notificaciones.DTOs.request.NotificacionRequestDTO;
import Servicio_notificaciones.dominio.Destinatario;
import Servicio_notificaciones.dominio.MedioNotificacion;
import Servicio_notificaciones.dominio.Notificacion;
import Servicio_notificaciones.repository.DestinatarioRepository;
import Servicio_notificaciones.repository.NotificacionRepository;
import Servicio_notificaciones.strategy.INotificador;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.stereotype.Service;

@Service
public class NotificacionService {

  private static final Logger log = LoggerFactory.getLogger(NotificacionService.class);

  private final NotificacionRepository repository;
  private final DestinatarioRepository destinatarioRepository;
  private final Map<MedioNotificacion, INotificador> canales;
  private final MeterRegistry meterRegistry;

  public NotificacionService(
      NotificacionRepository repository,
      DestinatarioRepository destinatarioRepository,
      List<INotificador> canales,
      MeterRegistry meterRegistry
  ) {
    this.repository = repository;
    this.destinatarioRepository = destinatarioRepository;
    //busca los component
    this.canales = canales.stream()
        .collect(Collectors.toMap(INotificador::medio, Function.identity()));
    this.meterRegistry = meterRegistry;
  }

  public Notificacion enviar(NotificacionRequestDTO notificacionRequest) {
    validarContacto(notificacionRequest);

    DestinatarioRequestDTO dto = notificacionRequest.getDestinatario();
    boolean[] esNuevo = {false};
    Destinatario destinatario = destinatarioRepository
          .findFirstByNombreAndEmailAndTelefonoAndWhatsapp(
                  dto.getNombre(), dto.getEmail(), dto.getTelefono(), dto.getWhatsapp())
          .orElseGet(() -> {
              esNuevo[0] = true;
              return destinatarioRepository.save(
                      new Destinatario(dto.getNombre(), dto.getEmail(), dto.getTelefono(), dto.getWhatsapp()));
          });
    log.info("[ENVIAR] destinatario {} (id={}) para medio={}",
          esNuevo[0] ? "creado" : "reutilizado", destinatario.getId(), notificacionRequest.getMedioNotificacion());
    Notificacion notificacion = new Notificacion(
        destinatario,
        notificacionRequest.getMedioNotificacion(),
        notificacionRequest.getAsunto(),
        notificacionRequest.getCuerpo()
    );

    repository.save(notificacion);

    // el Timer mide la duracion del envio al proveedor (Brevo/Twilio) y, por ser un Timer,
    // tambien cuenta cuantos envios hubo, separados por medio y resultado (ok | error).
    Timer.Sample muestra = Timer.start(meterRegistry);
    String resultado = "ok";

    try {
      INotificador notificador = canales.get(notificacionRequest.getMedioNotificacion());

      if (notificador == null) {
        throw new IllegalArgumentException(
            "No existe canal para el medio: " + notificacionRequest.getMedioNotificacion());
      }

      notificador.enviar(notificacion);
      notificacion.marcarCompletada();
      // CAMBIO: ya no se loguea el nombre del destinatario (dato personal); alcanza con el id.
      log.info("Notificación {} enviada correctamente por {}",
          notificacion.getId(), notificacion.getMedioNotificacion());

    } catch (Exception e) {
      resultado = "error";
      String causaRaiz = NestedExceptionUtils.getMostSpecificCause(e).getMessage();
      log.error("Falló el envío de la notificación {} por {}: {}",
          notificacion.getId(), notificacion.getMedioNotificacion(), causaRaiz, e);
      notificacion.marcarFallida(causaRaiz);
    } finally {
      muestra.stop(Timer.builder("notificaciones.envio.duracion")
          .description("Duración del envío al proveedor externo")
          .tag("medio", notificacionRequest.getMedioNotificacion().name())
          .tag("resultado", resultado)
          .publishPercentileHistogram()
          .register(meterRegistry));
    }

    repository.save(notificacion);
    return notificacion;

  }

  public List<Notificacion> enviarLote(LoteNotificacionRequestDTO request) {
    return request.getNotificaciones()
        .stream()
        .map(this::enviar)
        .toList();
  }

  public List<Notificacion> obtenerTodas() {
    return repository.findAll();
  }

  public Notificacion obtenerPorId(UUID id) {
    return repository.findById(id)
        .orElseThrow(() -> new IllegalArgumentException("No existe la notificación con id: " + id));
  }

  private void validarContacto(NotificacionRequestDTO request) {
    MedioNotificacion medio = request.getMedioNotificacion();

    boolean contactoValido = switch (medio) {
      case EMAIL -> request.getDestinatario().getEmail() != null
          && !request.getDestinatario().getEmail().isBlank();
      case SMS -> request.getDestinatario().getTelefono() != null
          && !request.getDestinatario().getTelefono().isBlank();
      case WHATSAPP -> request.getDestinatario().getWhatsapp() != null
          && !request.getDestinatario().getWhatsapp().isBlank();
    };

      if (!contactoValido) {
          log.warn("[VALIDACION] Rechazada: destinatario sin dato de contacto para medio={}", medio);
          throw new IllegalArgumentException("El destinatario no posee dato de contacto válido para el medio " + medio);
      }
  }

}
