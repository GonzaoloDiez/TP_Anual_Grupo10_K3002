package Servicio_notificaciones.strategy;

import Servicio_notificaciones.dominio.*;
import Servicio_notificaciones.dominio.MedioNotificacion;
import Servicio_notificaciones.dominio.Notificacion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class NotificadorEmail implements INotificador {

  private final RestTemplate restTemplate;
  private final String apiUrl;
  private final String apiKey;
  private final String remitenteEmail;
  private final String remitenteNombre;
  private static final Logger log = LoggerFactory.getLogger(NotificadorEmail.class);
  public NotificadorEmail(
      RestTemplateBuilder restTemplateBuilder,
      @Value("${brevo.api.url}") String apiUrl,
      @Value("${brevo.api.key}") String apiKey,
      @Value("${brevo.sender.email}") String remitenteEmail,
      @Value("${brevo.sender.name}") String remitenteNombre
  ) {
    this.restTemplate = restTemplateBuilder
        .setConnectTimeout(Duration.ofSeconds(5))
        .setReadTimeout(Duration.ofSeconds(10))
        .build();

    this.apiUrl = apiUrl;
    this.apiKey = apiKey;
    this.remitenteEmail = remitenteEmail;
    this.remitenteNombre = remitenteNombre;
  }

  @Override
  public MedioNotificacion medio() {
    return MedioNotificacion.EMAIL;
  }

  @Override
  public void enviar(Notificacion notificacion) {
    log.info("[ENVIO MAIL] LLega notificacion={}", notificacion.getId());
    Destinatario destinatario = notificacion.getDestinatario();

    BrevoEmailRequest request = new BrevoEmailRequest(
        new BrevoSender(
            remitenteNombre,
            remitenteEmail
        ),
        List.of(
            new BrevoDestinatario(
                destinatario.getNombre(),
                destinatario.getEmail()
            )
        ),
        notificacion.getAsunto(),
        notificacion.getCuerpo()
    );

    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.setAccept(List.of(MediaType.APPLICATION_JSON));
    headers.set("api-key", apiKey);

    HttpEntity<BrevoEmailRequest> peticion =
        new HttpEntity<>(request, headers);

    try {
      ResponseEntity<String> respuesta =
          restTemplate.exchange(
              apiUrl,
              HttpMethod.POST,
              peticion,
              String.class
          );

      if (!respuesta.getStatusCode().is2xxSuccessful()) {
          log.error("[ENVIO MAIL] Brevo respondió con estado " + respuesta.getStatusCode());
          throw new IllegalStateException(
            "Brevo respondió con estado "
                + respuesta.getStatusCode()
        );
      }
      log.info("[ENVIO MAIL] Notificacion {} enviado a {}", notificacion.getId(),notificacion.getDestinatario().getEmail());

    } catch (RestClientResponseException e) {
        log.error("[ENVIO MAIL] Brevo rechazó el envío. HTTP " + e.getStatusCode());
      throw new IllegalStateException(
          "Brevo rechazó el envío. HTTP "
              + e.getStatusCode().value()
              + ": "
              + e.getResponseBodyAsString(),
          e
      );
    }

  }

  private record BrevoSender(
      String name,
      String email
  ) {
  }

  private record BrevoDestinatario(
      String name,
      String email
  ) {
  }

  private record BrevoEmailRequest(
      BrevoSender sender,
      List<BrevoDestinatario> to,
      String subject,
      String textContent
  ) {
  }

/*
  private final JavaMailSender mailSender;

  public NotificadorEmail(JavaMailSender mailSender) {
    this.mailSender = mailSender;
  }

  @Override
  public MedioNotificacion medio(){
    return MedioNotificacion.EMAIL;
  }

  @Override
  public void enviar(Notificacion notificacion){

    SimpleMailMessage mensaje = new SimpleMailMessage();

    mensaje.setTo(notificacion.getDestinatario().getEmail());
    mensaje.setSubject(notificacion.getAsunto());
    mensaje.setText(notificacion.getCuerpo());

    mailSender.send(mensaje);
  }
*/
}
