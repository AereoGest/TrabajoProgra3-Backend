package com.example.aereopuerto.service;

import com.example.aereopuerto.model.SoporteFaq;
import com.example.aereopuerto.repository.SoporteFaqRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Precarga un conjunto inicial de preguntas frecuentes en la base de datos únicamente
 * cuando la tabla soporte_faq está vacía, permitiendo luego editarlas o sumar más desde el panel admin.
 */
@Component
@RequiredArgsConstructor
public class SoporteFaqInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SoporteFaqInitializer.class);

    private final SoporteFaqRepository faqRepository;

    @Override
    public void run(ApplicationArguments args) {
        try {
            if (faqRepository.count() > 0) {
                return;
            }
            LocalDateTime ahora = LocalDateTime.now();
            List<SoporteFaq> iniciales = List.of(
                    SoporteFaq.builder()
                            .pregunta("¿Cómo realizo el check-in online?")
                            .respuesta("Ingresá a Mis reservas desde tu cuenta, seleccioná tu reserva confirmada y presioná el botón de Check-in online. Si no elegiste asiento durante la compra, el sistema te asignará uno automáticamente en clase económica.")
                            .categoria("Check-in")
                            .palabrasClave("check-in, checkin, embarque, asiento, tarjeta")
                            .orden(1)
                            .activa(true)
                            .fechaCreacion(ahora)
                            .fechaActualizacion(ahora)
                            .build(),
                    SoporteFaq.builder()
                            .pregunta("¿Cuál es la política de devolución por cancelación?")
                            .respuesta("Si cancelás con 30 días o más de anticipación te devolvemos el 100%; entre 20 y 29 días el 50%; entre 11 y 19 días el 15%; con 10 días o menos no corresponde reembolso. Si la aerolínea cancela el vuelo, el reembolso es siempre del 100%.")
                            .categoria("Cancelaciones")
                            .palabrasClave("cancelar, cancelacion, reembolso, devolucion, reintegro")
                            .orden(2)
                            .activa(true)
                            .fechaCreacion(ahora)
                            .fechaActualizacion(ahora)
                            .build(),
                    SoporteFaq.builder()
                            .pregunta("¿Qué opciones de equipaje puedo agregar a mi pasaje?")
                            .respuesta("Al completar los datos de cada pasajero en el checkout podés agregar equipaje de mano, de cabina o de bodega según la disponibilidad de carga del avión asignado al vuelo.")
                            .categoria("Equipaje")
                            .palabrasClave("equipaje, valija, maleta, bodega, cabina, peso, kilos")
                            .orden(3)
                            .activa(true)
                            .fechaCreacion(ahora)
                            .fechaActualizacion(ahora)
                            .build(),
                    SoporteFaq.builder()
                            .pregunta("¿Cómo funciona el programa de millas?")
                            .respuesta("Con cada compra confirmada sumás 1 milla cada $100 abonados en dinero. Luego podés canjear tus millas en el paso de pago como descuento directo (1 milla = $1) en tu próxima reserva.")
                            .categoria("Millas")
                            .palabrasClave("millas, puntos, canjear, acumular, viajero frecuente")
                            .orden(4)
                            .activa(true)
                            .fechaCreacion(ahora)
                            .fechaActualizacion(ahora)
                            .build(),
                    SoporteFaq.builder()
                            .pregunta("¿Cómo creo y consulto alertas de precios de un vuelo?")
                            .respuesta("En el buscador de vuelos (/vuelos) tocá el ícono de campana sobre el vuelo que te interesa para activar una alerta y definir un precio objetivo opcional. Podés revisar todas tus alertas activas en Mis alertas (/alertas) y recibirás un correo automático cuando cambie la tarifa.")
                            .categoria("Alertas y Ofertas")
                            .palabrasClave("alerta, alertas, precio, descuento, promocion, oferta, campana")
                            .orden(5)
                            .activa(true)
                            .fechaCreacion(ahora)
                            .fechaActualizacion(ahora)
                            .build(),
                    SoporteFaq.builder()
                            .pregunta("¿Qué métodos de pago aceptan y cuándo recibo mi comprobante?")
                            .respuesta("Podés abonar con tarjeta a través de Mercado Pago y combinar el pago con tus millas acumuladas. Apenas se aprueba el pago te enviamos automáticamente la confirmación y el recibo de pago a tu correo electrónico.")
                            .categoria("Pagos")
                            .palabrasClave("pago, tarjeta, mercado pago, recibo, factura, comprobante")
                            .orden(6)
                            .activa(true)
                            .fechaCreacion(ahora)
                            .fechaActualizacion(ahora)
                            .build()
            );
            faqRepository.saveAll(iniciales);
        } catch (Exception e) {
            log.debug("No se precargaron FAQs iniciales de soporte: {}", e.getMessage());
        }
    }
}
