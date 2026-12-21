package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.dto.DestinoDTO;
import com.example.aereopuerto.dto.DestinoViajadoDTO;
import com.example.aereopuerto.dto.ModeracionRequest;
import com.example.aereopuerto.dto.ReviewDTO;
import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.model.Review;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.EstadoReserva;
import com.example.aereopuerto.repository.AeropuertoRepository;
import com.example.aereopuerto.repository.PasajeRepository;
import com.example.aereopuerto.repository.ReviewRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ReviewService {
    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final AeropuertoRepository aeropuertoRepository;
    private final PasajeRepository pasajeRepository;
    private final ImagenService imagenService;
    private final ReviewNotificacionService notificacionService;

    @Transactional(readOnly = true)
    public List<ReviewDTO> listarTodas() {
        return reviewRepository.findAllByOrderByFechaDesc()
                .stream().map(this::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public List<DestinoDTO> todosLosDestinos() {
        return aeropuertoRepository.findAll().stream()
                .map(a -> new DestinoDTO(a.getId(), a.getNombre(), a.getCiudad(), a.getPais()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DestinoViajadoDTO> destinosViajados(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));

        Set<Integer> opinados = new HashSet<>(reviewRepository.destinosOpinados(user.getId()));

        return pasajeRepository.destinosViajados(
                        user.getPersona().getId(),
                        EstadoReserva.CONFIRMADO,
                        ZonaHoraria.hoy(),
                        ZonaHoraria.horaActual())
                .stream()
                .map(a -> new DestinoViajadoDTO(a.getId(), a.getNombre(), a.getCiudad(),
                        a.getPais(), opinados.contains(a.getId())))
                .sorted(Comparator.comparing(DestinoViajadoDTO::yaOpino))
                .toList();
    }


    @Transactional(readOnly = true)
    public List<ReviewDTO> listar(Integer aeropuertoId) {
        return reviewRepository.findByDestinoIdOrderByFechaDesc(aeropuertoId)
                .stream().map(this::toDTO).toList();
    }

    @Transactional
    public ReviewDTO crear(Integer aeropuertoId, String email, int puntuacion,
                           String comentario, List<MultipartFile> fotos) {
        if (puntuacion < 1 || puntuacion > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La puntuación debe estar entre 1 y 5.");
        }

        String comentarioLimpio = null;
        if (comentario != null && !comentario.trim().isEmpty()) {
            comentarioLimpio = comentario.trim();
            if (comentarioLimpio.length() < 5) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El comentario debe tener al menos 5 caracteres.");
            }
            if (comentarioLimpio.length() > 1000) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El comentario no puede superar los 1000 caracteres.");
            }
        }

        List<MultipartFile> fotosNoVacias = fotos == null
                ? List.of()
                : fotos.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (fotosNoVacias.size() > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Podés subir hasta 5 fotografías por opinión.");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));

        // Se valida ANTES de subir nada a Cloudinary
        boolean viajo = pasajeRepository.haViajadoA(
                user.getPersona().getId(), aeropuertoId,
                EstadoReserva.CONFIRMADO, ZonaHoraria.hoy(), ZonaHoraria.horaActual());
        if (!viajo) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Solo podés opinar de destinos a los que ya viajaste");
        }
        if (reviewRepository.existsByUserIdAndDestinoId(user.getId(), aeropuertoId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ya dejaste una review para este destino");
        }

        Aeropuerto destino = aeropuertoRepository.findById(aeropuertoId)
                .orElseThrow(() -> new EntityNotFoundException("Destino no encontrado"));

        Review r = new Review();
        r.setDestino(destino);
        r.setUser(user);
        r.setPuntuacion(puntuacion);
        r.setComentario(comentarioLimpio);

        List<String> subidas = new ArrayList<>();
        try {
            for (MultipartFile f : fotosNoVacias) {
                String url = imagenService.subir(f, aeropuertoId);
                subidas.add(url);
                r.getFotos().add(url);
            }
            return toDTO(reviewRepository.save(r));
        } catch (RuntimeException ex) {
            // Limpia fotos ya subidas si falla alguna posterior o el guardado en BDD
            subidas.forEach(imagenService::eliminar);
            throw ex;
        }
    }

    @Transactional
    public ReviewDTO moderar(Long id, ModeracionRequest req) {
        if (req == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indicá qué cambios querés aplicar.");
        }
        Review r = reviewRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Review no encontrada"));

        boolean quitaComentario = req.eliminarComentario()
                && r.getComentario() != null && !r.getComentario().isBlank();
        List<String> aQuitar = req.fotosAEliminar() == null ? List.of()
                : req.fotosAEliminar().stream().distinct().filter(r.getFotos()::contains).toList();

        if (!quitaComentario && aQuitar.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No hay cambios para aplicar");
        }

        if (quitaComentario) r.setComentario(null);
        r.getFotos().removeAll(aQuitar);
        r.setModerada(true);
        Review guardada = reviewRepository.save(r);

        aQuitar.forEach(imagenService::eliminar);
        notificacionService.avisarModeracion(
                guardada.getUser().getEmail(),
                guardada.getUser().getPersona().getNombre(),
                etiquetaDestino(guardada.getDestino()),
                quitaComentario, aQuitar.size());

        return toDTO(guardada);
    }

    @Transactional
    public void eliminar(Long id) {
        Review r = reviewRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Review no encontrada"));

        String email = r.getUser().getEmail();
        String nombre = r.getUser().getPersona().getNombre();
        String destino = etiquetaDestino(r.getDestino());
        List<String> fotos = List.copyOf(r.getFotos());

        reviewRepository.delete(r);
        fotos.forEach(imagenService::eliminar);
        notificacionService.avisarEliminacion(email, nombre, destino);
    }

    private String etiquetaDestino(Aeropuerto a) {
        return a.getCiudad() + ", " + a.getPais() + " (" + a.getNombre() + ")";
    }

    private ReviewDTO toDTO(Review r) {
        String autor = r.getUser().getPersona().getNombre();
        Aeropuerto a = r.getDestino();
        return new ReviewDTO(r.getId(), autor, r.getPuntuacion(), r.getComentario(),
                List.copyOf(r.getFotos()), r.getFecha(), a.getId(), etiquetaDestino(a), r.isModerada());
    }
}

