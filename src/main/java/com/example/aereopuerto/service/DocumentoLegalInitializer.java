package com.example.aereopuerto.service;

import com.example.aereopuerto.model.DocumentoLegal;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import com.example.aereopuerto.repository.DocumentoLegalRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Crea borradores editables iniciales (v1) de Términos y Condiciones y Política de Privacidad
 * si no existen todavía, para que el administrador pueda completar y publicar el contenido definitivo.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentoLegalInitializer implements ApplicationRunner {

    private final DocumentoLegalRepository documentoRepository;

    @Override
    public void run(ApplicationArguments args) {
        try {
            asegurarDocumentoBase(
                    TipoDocumentoLegal.TERMINOS_CONDICIONES,
                    "Términos y Condiciones de Uso de AeroGest",
                    "Documento editable de Términos y Condiciones de Uso de AeroGest.\n\n"
                            + "Este texto corresponde a la versión base inicial (v1). "
                            + "Un administrador puede redactar y publicar aquí las condiciones definitivas de uso, "
                            + "compra de pasajes, cambios, cancelaciones y responsabilidades desde el panel de administración."
            );
            asegurarDocumentoBase(
                    TipoDocumentoLegal.POLITICA_PRIVACIDAD,
                    "Política de Privacidad de AeroGest",
                    "Documento editable de Política de Privacidad de AeroGest.\n\n"
                            + "Este texto corresponde a la versión base inicial (v1). "
                            + "Un administrador puede redactar y publicar aquí el tratamiento definitivo de datos personales, "
                            + "derechos de los titulares y canales de contacto desde el panel de administración."
            );
        } catch (Exception e) {
            log.warn("No se pudieron inicializar los documentos legales base: {}", e.getMessage());
        }
    }

    private void asegurarDocumentoBase(TipoDocumentoLegal tipo, String titulo, String contenido) {
        if (documentoRepository.findFirstByTipoAndActivoTrueOrderByVersionDesc(tipo).isPresent()) {
            return;
        }
        LocalDateTime ahora = ZonaHoraria.ahora();
        documentoRepository.save(DocumentoLegal.builder()
                .tipo(tipo)
                .version(1)
                .titulo(titulo)
                .contenido(contenido)
                .activo(true)
                .fechaPublicacion(ahora)
                .actualizadoPor("sistema")
                .build());
    }
}
