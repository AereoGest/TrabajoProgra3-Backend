package com.example.aereopuerto.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImagenService {

    private final Cloudinary cloudinary;

    public String subir (MultipartFile file, Integer aeropuertoId) {
        String type = file.getContentType();
        if (type == null || !type.startsWith("image/")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solo se permiten imágenes");
        }
        try {
            Map<?, ?> res = cloudinary.uploader().upload(file.getBytes(),
                    ObjectUtils.asMap(
                            "folder", "aerogest/destinos/" + aeropuertoId,
                            "resource_type", "image"));
            return (String) res.get("secure_url");
        } catch (IOException e) {
            throw new RuntimeException("Error al subir la imagen", e);
        }
    }

    public void eliminar(String url) {
        try {
            String publicId = extraerPublicId(url);
            if (publicId != null) {
                cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
            }
        } catch (Exception e) {
            log.warn("No se pudo borrar la imagen de Cloudinary: {}", e.getMessage());
        }
    }

    private String extraerPublicId(String url) {
        int i = url.indexOf("/upload/");
        if (i < 0) return null;
        String resto = url.substring(i + "/upload/".length()).replaceFirst("^v\\d+/", "");
        int punto = resto.lastIndexOf('.');
        return punto > 0 ? resto.substring(0, punto) : resto;
    }
}
