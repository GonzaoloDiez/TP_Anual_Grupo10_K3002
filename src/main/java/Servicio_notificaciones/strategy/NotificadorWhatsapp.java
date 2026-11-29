package Servicio_notificaciones.strategy;

import Servicio_notificaciones.dominio.MedioNotificacion;
import Servicio_notificaciones.dominio.Notificacion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class NotificadorWhatsapp implements INotificador {

  private static final Logger log = LoggerFactory.getLogger(NotificadorWhatsapp.class);

  @Override
  public MedioNotificacion medio(){
    return MedioNotificacion.WHATSAPP;
  }

  @Override
  public void enviar(Notificacion notificacion){
    // Antes: System.out.println con el telefono. Ahora va por SLF4J (con traceId) y sin dato personal.
    log.info("[SIMULACION WHATSAPP] notificacion={}", notificacion.getId());
  }

}
