package com.example.aereopuerto.service;

import com.example.aereopuerto.dto.OpenRouterApiKeyRequest;
import com.example.aereopuerto.dto.OpenRouterApiKeyResponse;
import com.example.aereopuerto.model.OpenRouterApiKey;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.EstadoClaveIa;
import com.example.aereopuerto.repository.OpenRouterApiKeyRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Gestión segura de múltiples API Keys de OpenRouter (cifradas en reposo),
 * selección con prioridad + cooldown y registro de estado/errores sin exponer claves.
 */
@Slf4j
@Service
public class OpenRouterKeyService {

    private static final int COOLDOWN_RATE_LIMIT_MINUTOS = 3;
    private static final int MAX_ETIQUETA = 100;
    private static final int MAX_ERROR_LEN = 280;

    private final OpenRouterApiKeyRepository repository;
    private final OpenRouterKeyCryptoService cryptoService;
    private final List<String> fallbackConfigKeys;

    @Autowired
    public OpenRouterKeyService(
            OpenRouterApiKeyRepository repository,
            OpenRouterKeyCryptoService cryptoService,
            @Value("${openrouter.api.keys:}") String openRouterApiKeysCsv,
            @Value("${openrouter.api.key:}") String openRouterApiKeySingle) {
        this.repository = repository;
        this.cryptoService = cryptoService;
        this.fallbackConfigKeys = parseFallbackKeys(openRouterApiKeysCsv, openRouterApiKeySingle);
    }

    public record ClaveCandidata(Integer id, String etiqueta, String apiKeyPlano, boolean desdeBase) {}

    @Transactional(readOnly = true)
    public List<OpenRouterApiKeyResponse> listarTodas() {
        return repository.findAllByOrderByPrioridadAscIdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public OpenRouterApiKeyResponse crear(OpenRouterApiKeyRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Los datos de la clave son obligatorios.");
        }
        String etiqueta = validarEtiqueta(req.getEtiqueta());
        String rawKey = validarApiKey(req.getApiKey());
        int prioridad = req.getPrioridad() != null ? req.getPrioridad() : 1;
        if (prioridad < 1 || prioridad > 100) {
            throw new IllegalArgumentException("La prioridad debe ser un número entero entre 1 y 100.");
        }
        boolean activa = req.getActiva() == null || req.getActiva();
        LocalDateTime ahora = ZonaHoraria.ahora();

        OpenRouterApiKey entity = OpenRouterApiKey.builder()
                .etiqueta(etiqueta)
                .claveCifrada(cryptoService.cifrar(rawKey))
                .claveEnmascarada(OpenRouterKeyCryptoService.enmascarar(rawKey))
                .activa(activa)
                .prioridad(prioridad)
                .estado(activa ? EstadoClaveIa.OPERATIVA : EstadoClaveIa.DESHABILITADA)
                .totalExitos(0L)
                .totalErrores(0L)
                .fechaCreacion(ahora)
                .fechaActualizacion(ahora)
                .build();

        return toResponse(repository.save(entity));
    }

    @Transactional
    public OpenRouterApiKeyResponse actualizar(Integer id, OpenRouterApiKeyRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Los datos de la clave son obligatorios.");
        }
        OpenRouterApiKey entity = buscar(id);
        entity.setEtiqueta(validarEtiqueta(req.getEtiqueta()));
        if (req.getPrioridad() != null) {
            if (req.getPrioridad() < 1 || req.getPrioridad() > 100) {
                throw new IllegalArgumentException("La prioridad debe ser un número entero entre 1 y 100.");
            }
            entity.setPrioridad(req.getPrioridad());
        }
        if (req.getApiKey() != null && !req.getApiKey().isBlank()) {
            String rawKey = validarApiKey(req.getApiKey());
            entity.setClaveCifrada(cryptoService.cifrar(rawKey));
            entity.setClaveEnmascarada(OpenRouterKeyCryptoService.enmascarar(rawKey));
            entity.setEstado(Boolean.TRUE.equals(entity.getActiva()) ? EstadoClaveIa.OPERATIVA : EstadoClaveIa.DESHABILITADA);
            entity.setUltimoError(null);
            entity.setCooldownHasta(null);
        }
        if (req.getActiva() != null) {
            aplicarEstadoActiva(entity, req.getActiva());
        }
        entity.setFechaActualizacion(ZonaHoraria.ahora());
        return toResponse(repository.save(entity));
    }

    @Transactional
    public OpenRouterApiKeyResponse cambiarEstadoActiva(Integer id, Boolean activa) {
        if (activa == null) {
            throw new IllegalArgumentException("El estado 'activa' es obligatorio.");
        }
        OpenRouterApiKey entity = buscar(id);
        aplicarEstadoActiva(entity, activa);
        entity.setFechaActualizacion(ZonaHoraria.ahora());
        return toResponse(repository.save(entity));
    }

    @Transactional
    public void eliminar(Integer id) {
        OpenRouterApiKey entity = buscar(id);
        repository.delete(entity);
    }

    /**
     * Devuelve la lista ordenada de claves candidatas para intentar failover:
     * 1) Claves activas en BDD sin cooldown activo (ordenadas por prioridad).
     * 2) Claves activas en BDD cuyo cooldown sigue vigente (último recurso antes del respaldo local).
     * 3) Claves de respaldo definidas en variables de entorno / YAML (sin duplicar).
     */
    @Transactional(readOnly = true)
    public List<ClaveCandidata> obtenerCandidatasActivas() {
        LocalDateTime ahora = ZonaHoraria.ahora();
        List<ClaveCandidata> inmediatas = new ArrayList<>();
        List<ClaveCandidata> enCooldown = new ArrayList<>();
        Set<String> vistas = new LinkedHashSet<>();

        List<OpenRouterApiKey> dbKeys = repository.findByActivaTrueOrderByPrioridadAscIdAsc();
        for (OpenRouterApiKey entity : dbKeys) {
            try {
                String plain = cryptoService.descifrar(entity.getClaveCifrada());
                if (plain == null || plain.isBlank() || !vistas.add(plain)) {
                    continue;
                }
                ClaveCandidata cand = new ClaveCandidata(entity.getId(), entity.getEtiqueta(), plain, true);
                boolean enEspera = entity.getCooldownHasta() != null && entity.getCooldownHasta().isAfter(ahora);
                boolean marcadaInvalida = entity.getEstado() == EstadoClaveIa.INVALIDA;
                if (marcadaInvalida) {
                    continue; // Clave ya marcada inválida: no interrumpir innecesariamente el flujo
                }
                if (enEspera) {
                    enCooldown.add(cand);
                } else {
                    inmediatas.add(cand);
                }
            } catch (Exception e) {
                log.warn("No se pudo descifrar la clave IA #{} ({})", entity.getId(), entity.getEtiqueta());
            }
        }

        List<ClaveCandidata> resultado = new ArrayList<>(inmediatas);
        resultado.addAll(enCooldown);

        int idx = 1;
        for (String fallback : fallbackConfigKeys) {
            if (vistas.add(fallback)) {
                resultado.add(new ClaveCandidata(null, "Configuración entorno #" + idx++, fallback, false));
            }
        }
        return resultado;
    }

    @Transactional
    public void registrarExito(ClaveCandidata cand) {
        if (cand == null || !cand.desdeBase() || cand.id() == null) return;
        repository.findById(cand.id()).ifPresent(entity -> {
            LocalDateTime ahora = ZonaHoraria.ahora();
            entity.setEstado(Boolean.TRUE.equals(entity.getActiva()) ? EstadoClaveIa.OPERATIVA : EstadoClaveIa.DESHABILITADA);
            entity.setUltimoUso(ahora);
            entity.setUltimoError(null);
            entity.setCooldownHasta(null);
            entity.setTotalExitos((entity.getTotalExitos() != null ? entity.getTotalExitos() : 0L) + 1L);
            entity.setFechaActualizacion(ahora);
            repository.save(entity);
        });
    }

    @Transactional
    public void registrarFallo(ClaveCandidata cand, EstadoClaveIa nuevoEstado, String motivoSanitizado) {
        if (cand == null) return;
        String motivoLimpio = sanitizarError(motivoSanitizado, cand.apiKeyPlano());
        log.warn("Clave IA '{}' falló con estado {}: {}", cand.etiqueta(), nuevoEstado, motivoLimpio);
        if (!cand.desdeBase() || cand.id() == null) return;
        repository.findById(cand.id()).ifPresent(entity -> {
            LocalDateTime ahora = ZonaHoraria.ahora();
            entity.setEstado(nuevoEstado != null ? nuevoEstado : EstadoClaveIa.ERROR);
            entity.setUltimoError(motivoLimpio);
            entity.setUltimoErrorFecha(ahora);
            if (nuevoEstado == EstadoClaveIa.RATE_LIMITED) {
                entity.setCooldownHasta(ahora.plusMinutes(COOLDOWN_RATE_LIMIT_MINUTOS));
            } else if (nuevoEstado == EstadoClaveIa.SIN_CREDITOS) {
                entity.setCooldownHasta(ahora.plusMinutes(15));
            }
            entity.setTotalErrores((entity.getTotalErrores() != null ? entity.getTotalErrores() : 0L) + 1L);
            entity.setFechaActualizacion(ahora);
            repository.save(entity);
        });
    }

    private OpenRouterApiKey buscar(Integer id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Clave de IA no encontrada. ID: " + id));
    }

    private static void aplicarEstadoActiva(OpenRouterApiKey entity, boolean activa) {
        entity.setActiva(activa);
        if (activa) {
            entity.setEstado(EstadoClaveIa.OPERATIVA);
            entity.setCooldownHasta(null);
            entity.setUltimoError(null);
        } else {
            entity.setEstado(EstadoClaveIa.DESHABILITADA);
        }
    }

    private static String validarEtiqueta(String etiqueta) {
        if (etiqueta == null || etiqueta.trim().isEmpty()) {
            throw new IllegalArgumentException("La etiqueta de la clave es obligatoria.");
        }
        String limpia = etiqueta.trim();
        if (limpia.length() < 2 || limpia.length() > MAX_ETIQUETA) {
            throw new IllegalArgumentException("La etiqueta debe tener entre 2 y " + MAX_ETIQUETA + " caracteres.");
        }
        if (!limpia.matches(".*[\\p{L}\\d].*")) {
            throw new IllegalArgumentException("La etiqueta debe contener caracteres válidos.");
        }
        return limpia;
    }

    private static String validarApiKey(String apiKey) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new IllegalArgumentException("La API Key es obligatoria.");
        }
        String limpia = apiKey.trim();
        if (limpia.length() < 12 || limpia.length() > 256 || limpia.contains(" ")) {
            throw new IllegalArgumentException("El formato de la API Key no es válido.");
        }
        return limpia;
    }

    private static String sanitizarError(String motivo, String rawKey) {
        if (motivo == null || motivo.isBlank()) return "Error al consultar el proveedor de IA.";
        String limpio = motivo;
        if (rawKey != null && !rawKey.isBlank()) {
            limpio = limpio.replace(rawKey, "***");
        }
        limpio = limpio.replaceAll("sk-[a-zA-Z0-9_-]{8,}", "***").trim();
        return limpio.length() > MAX_ERROR_LEN ? limpio.substring(0, MAX_ERROR_LEN) : limpio;
    }

    private static List<String> parseFallbackKeys(String csv, String single) {
        Set<String> keys = new LinkedHashSet<>();
        if (csv != null && !csv.isBlank()) {
            for (String part : csv.split("[,;\\n]")) {
                String k = part.trim();
                if (!k.isBlank()) keys.add(k);
            }
        }
        if (single != null && !single.isBlank()) {
            keys.add(single.trim());
        }
        return new ArrayList<>(keys);
    }

    private OpenRouterApiKeyResponse toResponse(OpenRouterApiKey e) {
        return OpenRouterApiKeyResponse.builder()
                .id(e.getId())
                .etiqueta(e.getEtiqueta())
                .claveEnmascarada(e.getClaveEnmascarada())
                .activa(e.getActiva())
                .prioridad(e.getPrioridad())
                .estado(e.getEstado())
                .ultimoError(e.getUltimoError())
                .ultimoUso(e.getUltimoUso())
                .ultimoErrorFecha(e.getUltimoErrorFecha())
                .cooldownHasta(e.getCooldownHasta())
                .totalExitos(e.getTotalExitos())
                .totalErrores(e.getTotalErrores())
                .fechaCreacion(e.getFechaCreacion())
                .fechaActualizacion(e.getFechaActualizacion())
                .build();
    }
}
