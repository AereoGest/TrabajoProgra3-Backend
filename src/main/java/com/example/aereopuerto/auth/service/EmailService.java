package com.example.aereopuerto.auth.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${app.frontend.url:https://aereogest.duckdns.org}")
    private String frontendUrl;

    @Async
    public void sendVerificationEmail(String toEmail, String verificationToken) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setSubject("Verificación de Cuenta - Aerolínea");
        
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
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setSubject("Restablecer Contraseña - Aerolínea");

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
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setSubject("Código de Autenticacion 2FA");
        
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
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setSubject("Tu vuelo fue cancelado - Reserva " + codigoReserva);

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
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setSubject("Tu vuelo fue reprogramado - Reserva " + codigoReserva);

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
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);
        message.setSubject("¡Reserva confirmada! - Código " + codigoReserva);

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

    /** Aviso automático cuando cambia el precio de un vuelo seguido en alertas o favoritos (SCRUM-97). */
    @Async
    public void sendCambioPrecioVueloEmail(String toEmail,
                                           String nombre,
                                           String rutaVuelo,
                                           String fechaSalida,
                                           Double precioAnterior,
                                           Double precioNuevo,
                                           String motivo) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail);

        boolean bajo = precioAnterior != null && precioNuevo != null && precioNuevo < precioAnterior;
        message.setSubject(bajo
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

    private static String formatearMonto(BigDecimal monto) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-AR")).format(monto);
    }
}
