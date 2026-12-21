package com.example.aereopuerto.auth.service;

import com.example.aereopuerto.model.enums.MetodosDePago;
import com.example.aereopuerto.service.ReciboPagoEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${app.frontend.url:https://aereogest.duckdns.org}")
    private String frontendUrl;

    @Value("${spring.mail.username:aerogest.oficial@gmail.com}")
    private String mailFrom;

    private SimpleMailMessage crearMensaje(String toEmail, String subject) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (mailFrom != null && !mailFrom.isBlank()) {
            message.setFrom(mailFrom);
        }
        message.setTo(toEmail);
        message.setSubject(subject);
        return message;
    }

    @Async
    public void sendVerificationEmail(String toEmail, String verificationToken) {
        SimpleMailMessage message = crearMensaje(toEmail, "Verificación de Cuenta - AeroGest");
        
        String verificationUrl = frontendUrl + "/verify?token=" + verificationToken;
        
        message.setText("Hola,\n\n" +
                "Gracias por registrarte en nuestra plataforma. " +
                "Por favor, verifica tu cuenta haciendo click en el siguiente enlace:\n\n" +
                verificationUrl + "\n\n" +
                "Saludos,\nEl equipo de AeroGest");
        
        mailSender.send(message);
    }

    @Async
    public void sendPasswordResetEmail(String toEmail, String resetToken) {
        SimpleMailMessage message = crearMensaje(toEmail, "Restablecer Contraseña - AeroGest");

        String resetUrl = frontendUrl + "/reset-password?token=" + resetToken;

        message.setText("Hola,\n\n" +
                "Recibimos una solicitud para restablecer tu contraseña. " +
                "Haz clic en el siguiente enlace para crear una nueva contraseña:\n\n" +
                resetUrl + "\n\n" +
                "Este enlace expirará en 1 hora.\n\n" +
                "Si no solicitaste este cambio, ignora este mensaje.\n\n" +
                "Saludos,\nEl equipo de AeroGest");

        mailSender.send(message);
    }

    @Async
    public void sendTwoFactorCode(String toEmail, String code) {
        SimpleMailMessage message = crearMensaje(toEmail, "Código de verificación - AeroGest");
        
        message.setText("Hola,\n\n" +
                "Tu código de autenticacion de dos factores es:\n\n" +
                code + "\n\n" +
                "Si no intentaste iniciar sesion, ignora este mensaje.\n\n" +
                "Saludos,\nEl equipo de AeroGest");

        mailSender.send(message);
    }

    /** Aviso al cliente de que su reserva se canceló porque la aerolínea canceló el vuelo. */
    @Async
    public void sendVueloCanceladoEmail(String toEmail, String nombre, String codigoReserva,
                                        String descripcionVuelo, BigDecimal montoReembolso) {
        SimpleMailMessage message = crearMensaje(toEmail, "Tu vuelo fue cancelado - Reserva " + codigoReserva);

        String saludo = (nombre == null || nombre.isBlank() || "Pendiente".equals(nombre))
                ? "Hola,\n\n" : "Hola " + nombre + ",\n\n";

        String reembolso = montoReembolso != null && montoReembolso.signum() > 0
                ? "Vamos a reintegrarte el 100% de lo abonado: " + formatearMonto(montoReembolso) + ".\n\n"
                : "Como la reserva todavía no estaba pagada, no se realizó ningún cobro.\n\n";

        message.setText(saludo +
                "Lamentamos informarte que el vuelo " + descripcionVuelo + " fue cancelado por la aerolínea.\n\n" +
                "Tu reserva " + codigoReserva + " quedó cancelada.\n" +
                reembolso +
                "Podés ver el detalle en Mis reservas: " + frontendUrl + "/reservas\n\n" +
                "Disculpá las molestias.\n\n" +
                "Saludos,\nEl equipo de AeroGest");

        mailSender.send(message);
    }

    /** Aviso al cliente de que un vuelo comprado fue reprogramado (cambio de estado o de fecha/horario). */
    @Async
    public void sendVueloReprogramadoEmail(String toEmail, String nombre, String codigoReserva,
                                           String rutaVuelo, String horarioAnterior, String horarioNuevo) {
        SimpleMailMessage message = crearMensaje(toEmail, "Tu vuelo fue reprogramado - Reserva " + codigoReserva);

        String saludo = (nombre == null || nombre.isBlank() || "Pendiente".equals(nombre))
                ? "Hola,\n\n" : "Hola " + nombre + ",\n\n";

        StringBuilder cuerpo = new StringBuilder();
        cuerpo.append(saludo)
                .append("Te informamos que el vuelo ").append(rutaVuelo)
                .append(" asociado a tu reserva ").append(codigoReserva)
                .append(" fue reprogramado.\n\n");

        if (horarioAnterior != null && !horarioAnterior.isBlank()) {
            cuerpo.append("• Horario anterior: ").append(horarioAnterior).append("\n");
        }
        if (horarioNuevo != null && !horarioNuevo.isBlank()) {
            cuerpo.append("• Nuevo horario: ").append(horarioNuevo).append("\n");
        }
        cuerpo.append("\nPodés ver el detalle actualizado en Mis reservas: ")
                .append(frontendUrl).append("/reservas\n\n")
                .append("Disculpá las molestias.\n\n")
                .append("Saludos,\nEl equipo de AeroGest");

        message.setText(cuerpo.toString());
        mailSender.send(message);
    }

    /** Aviso al cliente de que su reserva fue confirmada tras el pago exitoso. */
    @Async
    public void sendReservaConfirmadaEmail(String toEmail, String nombre, String codigoReserva,
                                           String descripcionVuelo, BigDecimal total) {
        SimpleMailMessage message = crearMensaje(toEmail, "¡Reserva confirmada! - Código " + codigoReserva);

        String saludo = (nombre == null || nombre.isBlank() || "Pendiente".equals(nombre))
                ? "Hola,\n\n" : "Hola " + nombre + ",\n\n";

        String totalStr = total != null ? formatearMonto(total) : "$ 0";

        message.setText(saludo +
                "¡Tu pago fue aprobado y tu reserva está confirmada!\n\n" +
                "Detalles de tu reserva:\n" +
                "• Código de reserva: " + codigoReserva + "\n" +
                (descripcionVuelo != null && !descripcionVuelo.isBlank() ? "• Vuelo: " + descripcionVuelo + "\n" : "") +
                "• Total abonado: " + totalStr + "\n\n" +
                "Podés consultar tus pasajes y realizar el check-in online desde tu cuenta:\n" +
                frontendUrl + "/reservas\n\n" +
                "¡Te deseamos un excelente vuelo!\n\n" +
                "Saludos,\nEl equipo de AeroGest");

        mailSender.send(message);
    }

    /** Envía al cliente el recibo/comprobante detallado del pago aprobado (SCRUM-93). */
    @Async
    public void sendReciboPagoEmail(ReciboPagoEvent recibo) {
        if (recibo == null || recibo.emailDestinatario() == null || recibo.emailDestinatario().isBlank()) {
            return;
        }
        String nroComprobante = recibo.facturaId() != null
                ? String.format("REC-%06d", recibo.facturaId())
                : recibo.codigoReserva();

        SimpleMailMessage message = crearMensaje(
                recibo.emailDestinatario(),
                "Recibo de pago " + nroComprobante + " - Reserva " + recibo.codigoReserva());

        String saludo = (recibo.nombreTitular() == null || recibo.nombreTitular().isBlank() || "Pendiente".equals(recibo.nombreTitular()))
                ? "Hola,\n\n" : "Hola " + recibo.nombreTitular() + ",\n\n";

        StringBuilder cuerpo = new StringBuilder();
        cuerpo.append(saludo)
                .append("Adjuntamos el recibo oficial de tu compra en AeroGest:\n\n")
                .append("── Comprobante de pago ──\n")
                .append("• N.º de comprobante: ").append(nroComprobante).append("\n")
                .append("• Código de reserva: ").append(recibo.codigoReserva()).append("\n");

        if (recibo.fechaEmision() != null) {
            cuerpo.append("• Fecha de emisión: ")
                    .append(recibo.fechaEmision().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")))
                    .append("\n");
        }
        if (recibo.mercadoPagoId() != null) {
            cuerpo.append("• ID de operación: ").append(recibo.mercadoPagoId()).append("\n");
        }
        if (recibo.cuil() != null && !recibo.cuil().isBlank()) {
            cuerpo.append("• CUIL/CUIT: ").append(recibo.cuil()).append("\n");
        }
        if (recibo.situacionFiscal() != null && !recibo.situacionFiscal().isBlank()) {
            cuerpo.append("• Situación fiscal: ").append(recibo.situacionFiscal()).append("\n");
        }
        cuerpo.append("• Medio de pago: ").append(etiquetaMetodoPago(recibo.metodoDePago()));
        if (recibo.cuotas() != null && recibo.cuotas() > 1) {
            cuerpo.append(" (").append(recibo.cuotas()).append(" cuotas)");
        }
        cuerpo.append("\n");

        if (recibo.descripcionVuelo() != null && !recibo.descripcionVuelo().isBlank()) {
            cuerpo.append("\n── Detalle del viaje ──\n")
                    .append("• Vuelo: ").append(recibo.descripcionVuelo()).append("\n");
        }
        if (recibo.pasajeros() != null && !recibo.pasajeros().isEmpty()) {
            cuerpo.append("• Pasajeros:\n");
            for (String p : recibo.pasajeros()) {
                cuerpo.append("  - ").append(p).append("\n");
            }
        }

        cuerpo.append("\n── Resumen de importes ──\n");
        if (recibo.montoDescuentoPersonal() != null && recibo.montoDescuentoPersonal().signum() > 0) {
            cuerpo.append("• Descuento personal");
            if (recibo.porcentajeDescuentoPersonal() != null) {
                cuerpo.append(" (").append(recibo.porcentajeDescuentoPersonal().stripTrailingZeros().toPlainString()).append("%)");
            }
            cuerpo.append(": -").append(formatearMonto(recibo.montoDescuentoPersonal())).append("\n");
        }
        if (recibo.valorReserva() != null) {
            cuerpo.append("• Importe de la reserva: ").append(formatearMonto(recibo.valorReserva())).append("\n");
        }
        if (recibo.millasCanjeadas() != null && recibo.millasCanjeadas() > 0) {
            cuerpo.append("• Millas canjeadas: ").append(recibo.millasCanjeadas())
                    .append(" (-").append(formatearMonto(BigDecimal.valueOf(recibo.millasCanjeadas()))).append(")\n");
        }
        BigDecimal totalDinero = recibo.totalCobradoEnDinero() != null ? recibo.totalCobradoEnDinero() : BigDecimal.ZERO;
        cuerpo.append("• Total abonado: ").append(formatearMonto(totalDinero)).append("\n");
        if (recibo.millasGanadas() != null && recibo.millasGanadas() > 0) {
            cuerpo.append("• Millas sumadas por esta compra: ").append(recibo.millasGanadas()).append("\n");
        }

        cuerpo.append("\nPodés consultar tus reservas y comprobantes en: ")
                .append(frontendUrl).append("/reservas\n\n")
                .append("Conservá este correo como constancia de pago.\n\n")
                .append("Saludos,\nEl equipo de AeroGest");

        message.setText(cuerpo.toString());
        mailSender.send(message);
    }

    private static String etiquetaMetodoPago(MetodosDePago metodo) {
        if (metodo == null) return "Mercado Pago";
        return switch (metodo) {
            case TARJETA_CREDITO -> "Tarjeta de crédito";
            case TARJETA_DEBITO -> "Tarjeta de débito";
            case TRANSFERENCIA -> "Transferencia bancaria";
            case MERCADOPAGO -> "Mercado Pago";
            case MILLAS -> "Millas AeroGest";
        };
    }

    /** Aviso automático cuando cambia el precio de un vuelo seguido en alertas o favoritos (SCRUM-97). */
    @Async
    public void sendCambioPrecioVueloEmail(String toEmail,
                                           String nombre,
                                           String rutaVuelo,
                                           String fechaSalida,
                                           Double precioAnterior,
                                           Double precioNuevo,
                                           String motivo) {
        boolean bajo = precioAnterior != null && precioNuevo != null && precioNuevo < precioAnterior;
        SimpleMailMessage message = crearMensaje(
                toEmail,
                bajo
                        ? "¡Bajó el precio de tu vuelo! - " + rutaVuelo
                        : "Actualización de precio de vuelo - " + rutaVuelo);

        String saludo = (nombre == null || nombre.isBlank() || "Pendiente".equals(nombre))
                ? "Hola,\n\n" : "Hola " + nombre + ",\n\n";

        String anteriorStr = precioAnterior != null ? formatearMonto(BigDecimal.valueOf(precioAnterior)) : "—";
        String nuevoStr = precioNuevo != null ? formatearMonto(BigDecimal.valueOf(precioNuevo)) : "—";

        String variacion = "";
        if (precioAnterior != null && precioNuevo != null && precioAnterior > 0) {
            double diff = precioNuevo - precioAnterior;
            long pct = Math.round((Math.abs(diff) / precioAnterior) * 100.0);
            String diffStr = formatearMonto(BigDecimal.valueOf(Math.abs(diff)));
            variacion = diff < 0
                    ? "• Variación: bajó " + diffStr + " (-" + pct + "%)\n"
                    : "• Variación: subió " + diffStr + " (+" + pct + "%)\n";
        }

        String motivoTexto = (motivo != null && !motivo.isBlank()) ? motivo : "alertas o favoritos";

        message.setText(saludo +
                "Te avisamos que cambió el precio de un vuelo incluido en tus " + motivoTexto + ":\n\n" +
                "• Vuelo: " + rutaVuelo + "\n" +
                (fechaSalida != null && !fechaSalida.isBlank() ? "• Salida: " + fechaSalida + "\n" : "") +
                "• Precio anterior: " + anteriorStr + "\n" +
                "• Nuevo precio: " + nuevoStr + "\n" +
                variacion + "\n" +
                "Podés revisar el vuelo y realizar tu compra en:\n" +
                frontendUrl + "/vuelos\n\n" +
                "Para gestionar tus alertas activas ingresá a:\n" +
                frontendUrl + "/alertas\n\n" +
                "Saludos,\nEl equipo de AeroGest");

        mailSender.send(message);
    }

    /** Notifica por correo al usuario cuando un agente o administrador responde su ticket de soporte. */
    @Async
    public void sendRespuestaSoporteEmail(String toEmail,
                                          String nombreUsuario,
                                          Integer ticketId,
                                          String asunto,
                                          String nombreAgente,
                                          String contenidoRespuesta) {
        if (toEmail == null || toEmail.isBlank() || ticketId == null) {
            return;
        }
        String asuntoLimpio = (asunto != null && !asunto.isBlank()) ? asunto.trim() : "Consulta de soporte";
        SimpleMailMessage message = crearMensaje(
                toEmail.trim(),
                "Nueva respuesta en tu ticket #" + ticketId + " - " + asuntoLimpio);

        String saludo = (nombreUsuario == null || nombreUsuario.isBlank() || "Pendiente".equals(nombreUsuario))
                ? "Hola,\n\n" : "Hola " + nombreUsuario.trim() + ",\n\n";

        String agente = (nombreAgente != null && !nombreAgente.isBlank())
                ? nombreAgente.trim() : "el equipo de soporte";

        String extracto = contenidoRespuesta != null ? contenidoRespuesta.trim() : "";
        if (extracto.length() > 600) {
            extracto = extracto.substring(0, 600) + "...";
        }

        String enlaceTicket = frontendUrl + "/soporte?tab=humano&ticket=" + ticketId;

        message.setText(saludo +
                "Recibiste una nueva respuesta de " + agente + " en tu ticket de soporte #" + ticketId + ".\n\n" +
                "• Ticket: #" + ticketId + "\n" +
                "• Asunto: " + asuntoLimpio + "\n\n" +
                "Respuesta recibida:\n" +
                "\"" + extracto + "\"\n\n" +
                "Podés ver la conversación completa y responder directamente ingresando a:\n" +
                enlaceTicket + "\n\n" +
                "Saludos,\nEl equipo de AeroGest");

        mailSender.send(message);
    }

    private static String formatearMonto(BigDecimal monto) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-AR")).format(monto);
    }
}
