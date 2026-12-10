
package Servicio_notificaciones.strategy;

import Servicio_notificaciones.dominio.MedioNotificacion;
import Servicio_notificaciones.dominio.Notificacion;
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

@Component
public class NotificadorWhatsapp implements INotificador {

  private final RestTemplate restTemplate;
  private final String apiUrl;
  private final String accountSid;
  private final String authToken;
  private final String numeroRemitente;
  private final String contentSid;

  public NotificadorWhatsapp(
      RestTemplateBuilder restTemplateBuilder,
      @Value("${twilio.sms.url}") String apiUrl,
      @Value("${twilio.account-sid}") String accountSid,
      @Value("${twilio.auth-token}") String authToken,
      @Value("${twilio.whatsapp.phone-number}") String numeroRemitente,
      @Value("${twilio.whatsapp.content-sid}") String contentSid
  ) {
    this.restTemplate = restTemplateBuilder
        .setConnectTimeout(Duration.ofSeconds(5))
        .setReadTimeout(Duration.ofSeconds(10))
        .build();

    this.apiUrl = apiUrl;
    this.accountSid = accountSid;
    this.authToken = authToken;
    this.numeroRemitente = numeroRemitente;
    this.contentSid = contentSid;
  }

  @Override
  public MedioNotificacion medio() {
    return MedioNotificacion.WHATSAPP;
  }

  @Override
  public void enviar(Notificacion notificacion) {

    String telefonoDestinatario =
        notificacion.getDestinatario().getWhatsapp();

    validarTelefono(telefonoDestinatario);
    validarConfiguracion();

    HttpHeaders headers = new HttpHeaders();

    headers.setContentType(
        MediaType.APPLICATION_FORM_URLENCODED
    );

    headers.setAccept(List.of(MediaType.APPLICATION_JSON));
    headers.setBasicAuth(accountSid, authToken);

    MultiValueMap<String, String> body =
        new LinkedMultiValueMap<>();

    body.add("To", "whatsapp:" + telefonoDestinatario);
    body.add("From", "whatsapp:" + numeroRemitente);
    body.add("ContentSid", contentSid);

    HttpEntity<MultiValueMap<String, String>> request =
        new HttpEntity<>(body, headers);

    try {
      ResponseEntity<String> response =
          restTemplate.exchange(
              apiUrl,
              HttpMethod.POST,
              request,
              String.class,
              accountSid
          );

      if (!response.getStatusCode().is2xxSuccessful()) {
        throw new IllegalStateException(
            "Twilio respondió con estado "
                + response.getStatusCode()
        );
      }

    } catch (RestClientResponseException e) {
      throw new IllegalStateException(
          "Twilio rechazó el WhatsApp. HTTP "
              + e.getStatusCode().value(),
          e
      );
    }
  }

  private void validarTelefono(String telefono) {

    if (telefono == null ||
        !telefono.matches("^\\+[1-9]\\d{7,14}$")) {

      throw new IllegalArgumentException(
          "El número de WhatsApp debe tener formato E.164. "
              + "Ejemplo: +5491123456789"
      );
    }
  }

  private void validarConfiguracion() {

    if (accountSid == null || accountSid.isBlank()) {
      throw new IllegalStateException(
          "No se configuró TWILIO_ACCOUNT_SID"
      );
    }

    if (authToken == null || authToken.isBlank()) {
      throw new IllegalStateException(
          "No se configuró TWILIO_AUTH_TOKEN"
      );
    }

    validarTelefono(numeroRemitente);

    if (contentSid == null ||
        !contentSid.matches("^HX[0-9a-fA-F]{32}$")) {

      throw new IllegalStateException(
          "TWILIO_WHATSAPP_CONTENT_SID inválido"
      );
    }
  }
}
