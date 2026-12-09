package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.dto.DestinoDTO;
import com.example.aereopuerto.dto.DestinoViajadoDTO;
import com.example.aereopuerto.dto.ReviewDTO;
import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.model.Review;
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

import java.time.LocalDate;
import java.time.LocalTime;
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
                        LocalDate.now(),
                        LocalTime.now())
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
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La puntuación va de 1 a 5");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));

        // Se valida ANTES de subir nada a Cloudinary
        boolean viajo = pasajeRepository.haViajadoA(
                user.getPersona().getId(), aeropuertoId,
                EstadoReserva.CONFIRMADO, LocalDate.now(), LocalTime.now());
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
        r.setComentario(comentario);

        if (fotos != null) {
            fotos.stream().limit(5)
                    .map(f -> imagenService.subir(f, aeropuertoId))
                    .forEach(r.getFotos()::add);
        }
        return toDTO(reviewRepository.save(r));
    }

    private ReviewDTO toDTO(Review r) {
        String autor = r.getUser().getPersona().getNombre();
        Aeropuerto a = r.getDestino();
        String destino = a.getCiudad() + ", " + a.getPais() + " (" + a.getNombre() + ")";
        return new ReviewDTO(r.getId(), autor, r.getPuntuacion(), r.getComentario(),
                List.copyOf(r.getFotos()), r.getFecha(), a.getId(), destino);
    }
}

