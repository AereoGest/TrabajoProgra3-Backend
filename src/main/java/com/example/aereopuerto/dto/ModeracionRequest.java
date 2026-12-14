package com.example.aereopuerto.dto;

import java.util.List;

public record ModeracionRequest(boolean eliminarComentario, List<String> fotosAEliminar) { }
