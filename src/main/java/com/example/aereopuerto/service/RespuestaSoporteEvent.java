package com.example.aereopuerto.service;

/**
 * Evento publicado cuando un integrante de soporte o administrador responde un ticket,
 * para disparar el correo al usuario recién al confirmarse la transacción.
 */
public record RespuestaSoporteEvent(
        Integer mensajeId,
        Integer ticketId,
        String asunto,
        String emailDestinatario,
        String nombreUsuario,
        String nombreAgente,
        String contenidoRespuesta
) {}
