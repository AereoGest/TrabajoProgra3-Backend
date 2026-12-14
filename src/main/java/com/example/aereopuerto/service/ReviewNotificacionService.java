package com.example.aereopuerto.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReviewNotificacionService {

    private final JavaMailSender mailSender;

    public void avisarModeracion(String email, String nombre, String destino,
                                 boolean comentarioEliminado, int fotosEliminadas) {
        StringBuilder cambios = new StringBuilder();
        if (comentarioEliminado) cambios.append("- Se eliminó tu comentario.\n");
        if (fotosEliminadas > 0) {
            cambios.append("- Se ").append(fotosEliminadas == 1 ? "eliminó 1 foto.\n"
                    : "eliminaron " + fotosEliminadas + " fotos.\n");
        }

        String cuerpo = "Hola " + nombre + ",\n\n"
                + "Un administrador de AeroGest revisó tu opinión sobre " + destino
                + " y le hizo estos cambios:\n\n" + cambios
                + "\nTu puntuación se mantiene igual y tu opinión sigue publicada, "
                + "con un aviso de que fue moderada.\n\n"
                + "El equipo de AeroGest";
        enviar(email, "Tu opinión fue modificada por un administrador", cuerpo);
    }

    public void avisarEliminacion(String email, String nombre, String destino) {
        String cuerpo = "Hola " + nombre + ",\n\n"
                + "Un administrador de AeroGest eliminó tu opinión sobre " + destino + ".\n\n"
                + "Si querés, podés volver a dejar una nueva opinión sobre ese destino.\n"
                + "El equipo de AeroGest";
        enviar(email, "Tu opinión fue eliminada por un administrador", cuerpo);
    }

    private void enviar(String para, String asunto, String cuerpo) {
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setTo(para);
            m.setSubject(asunto);
            m.setText(cuerpo);
            mailSender.send(m);
        } catch (Exception e) {
            log.warn("No se pudo enviar el mail a {}: {}", para, e.getMessage());
        }
    }
}
