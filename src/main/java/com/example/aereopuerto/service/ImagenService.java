package com.example.aereopuerto.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.Transformation;
import com.cloudinary.utils.ObjectUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Gestión de imágenes en Cloudinary con validación estricta de MIME/tamaño
 * y conversión automática optimizada a WebP al subir.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImagenService {

    private static final long MAX_BYTES_IMAGEN = 5L * 1024L * 1024L; // 5 MB por archivo
    private static final Set<String> TIPOS_PERMITIDOS = Set.of(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp",
            "image/avif",
            "image/heic",
            "image/heif"
    );

    private final Cloudinary cloudinary;

    public String subir(MultipartFile file, Integer aeropuertoId) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El archivo de imagen está vacío.");
        }
        String type = file.getContentType() != null ? file.getContentType().trim().toLowerCase(Locale.ROOT) : "";
        if (!TIPOS_PERMITIDOS.contains(type)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Formato de imagen no permitido. Usá JPG, PNG, WebP o AVIF.");
        }
        if (file.getSize() > MAX_BYTES_IMAGEN) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cada imagen puede pesar como máximo 5 MB.");
        }
        try {
            Transformation<?> optimizacion = new Transformation<>()
                    .width(1920)
                    .height(1920)
                    .crop("limit")
                    .quality("auto:good");

            Map<?, ?> res = cloudinary.uploader().upload(file.getBytes(),
                    ObjectUtils.asMap(
                            "folder", "aerogest/destinos/" + aeropuertoId,
                            "resource_type", "image",
                            "format", "webp",
                            "transformation", optimizacion));
            return (String) res.get("secure_url");
        } catch (IOException e) {
            throw new RuntimeException("No se pudo subir la imagen en este momento.", e);
        }
    }

    public void eliminar(String url) {
        if (url == null || url.isBlank()) return;
        try {
            String publicId = extraerPublicId(url);
            if (publicId != null) {
                cloudinary.uploader().destroy(publicId, ObjectUtils.emptyMap());
            }
        } catch (Exception e) {
            log.warn("No se pudo borrar la imagen de Cloudinary: {}", e.getMessage());
        }
    }

    static String extraerPublicId(String url) {
        if (url == null) return null;
        int i = url.indexOf("/upload/");
        if (i < 0) return null;
        String resto = url.substring(i + "/upload/".length())
                .replaceFirst("^(?:[^/]+/)*v\\d+/", "");
        int punto = resto.lastIndexOf('.');
        return punto > 0 ? resto.substring(0, punto) : resto;
    }
}
