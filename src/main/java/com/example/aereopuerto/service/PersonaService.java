package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.PersonaInvalidaException;
import com.example.aereopuerto.Specifications.PersonaSpecification;
import com.example.aereopuerto.auth.dto.CompletarPerfilRequest;
import com.example.aereopuerto.auth.dto.ReglasDatosPersonales;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.Identificador;
import com.example.aereopuerto.model.enums.Sexo;
import com.example.aereopuerto.repository.PersonaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PersonaService {

    @Autowired
    private final PersonaRepository personaRepository;
    private final UserRepository userRepository;

    @Cacheable(value = "clientes", key = "#id")
    public Persona obtenerClientePorId(Integer id) {
        Persona persona = personaRepository.findById(id)
                .orElseThrow(() -> new PersonaInvalidaException("Persona no encontrado. ID: " + id));
        enriquecerEmail(persona);
        return persona;
    }

    @Cacheable(value = "clientes", key = "'todos'")
    public List<Persona> obtenerTodosLosClientes() {
        List<Persona> personas = personaRepository.findAll();
        personas.forEach(this::enriquecerEmail);
        return personas;
    }

    private void enriquecerEmail(Persona persona) {
        if (persona != null && persona.getId() != null && userRepository != null) {
            userRepository.findByPersonaId(persona.getId())
                    .ifPresent(u -> persona.setEmail(u.getEmail()));
        }
    }

    @CachePut(value = "clientes", key = "#result.id")
    @CacheEvict(value = "clientes", key = "'todos'")
    public Persona crearCliente(Persona persona) {
        if (persona == null) {
            throw new PersonaInvalidaException("Los datos de la persona son obligatorios.");
        }
        validarDatosPersona(persona);
        // Bloquea mass-assignment de ID existente o saldo de millas arbitrario
        Persona nueva = Persona.builder()
                .nombre(persona.getNombre().trim())
                .apellido(persona.getApellido().trim())
                .fechaNacimiento(persona.getFechaNacimiento())
                .identificador(persona.getIdentificador())
                .numeroIdentificador(ReglasDatosPersonales.normalizarDocumentoEstricto(
                        persona.getIdentificador(), persona.getNumeroIdentificador()))
                .sexo(persona.getSexo())
                .saldoMillas(0)
                .build();
        return personaRepository.save(nueva);
    }

    @CachePut(value = "clientes", key = "#result.id")
    @CacheEvict(value = "clientes", key = "'todos'")
    public Persona actualizarCliente(Integer id, Persona persona) {
        if (persona == null) {
            throw new PersonaInvalidaException("Los datos de la persona son obligatorios.");
        }
        Persona c = personaRepository.findById(id)
                .orElseThrow(() -> new PersonaInvalidaException("Persona no encontrado. ID: " + id));

        validarDatosPersona(persona);

        if (persona.getFechaNacimiento() != null) {
            c.setFechaNacimiento(persona.getFechaNacimiento());
        }

        c.setNombre(persona.getNombre().trim());
        c.setApellido(persona.getApellido().trim());
        c.setIdentificador(persona.getIdentificador());
        c.setNumeroIdentificador(ReglasDatosPersonales.normalizarDocumentoEstricto(
                persona.getIdentificador(), persona.getNumeroIdentificador()));
        c.setSexo(persona.getSexo());

        return personaRepository.save(c);
    }

    private void validarDatosPersona(Persona persona) {
        if (!ReglasDatosPersonales.nombreValido(persona.getNombre())) {
            throw new PersonaInvalidaException("Nombre inválido: " + ReglasDatosPersonales.MENSAJE_NOMBRE);
        }
        if (!ReglasDatosPersonales.nombreValido(persona.getApellido())) {
            throw new PersonaInvalidaException("Apellido inválido: " + ReglasDatosPersonales.MENSAJE_NOMBRE);
        }
        if (persona.getIdentificador() != null && persona.getNumeroIdentificador() != null
                && !ReglasDatosPersonales.documentoValido(persona.getIdentificador(), persona.getNumeroIdentificador())) {
            throw new PersonaInvalidaException("El número de documento no es válido para " + persona.getIdentificador());
        }
        if (persona.getFechaNacimiento() != null) {
            validarFechaNacimiento(persona.getFechaNacimiento());
        }
    }

    private void validarFechaNacimiento(LocalDate fechaNacimiento) {
        if (fechaNacimiento.isBefore(CompletarPerfilRequest.FECHA_NACIMIENTO_MINIMA)) {
            throw new PersonaInvalidaException("La fecha de nacimiento no puede ser anterior al 01/01/1900");
        }
        if (!fechaNacimiento.isBefore(ZonaHoraria.hoy())) {
            throw new PersonaInvalidaException("La fecha de nacimiento debe ser anterior a hoy");
        }
    }

    @Caching(evict = {
            @CacheEvict(value = "clientes", key = "#id"),
            @CacheEvict(value = "clientes", key = "'todos'")
    })
    public void eliminarCliente(Integer id) {
        personaRepository.deleteById(id);
    }

    @CacheEvict(value = "clientes", key = "'todos'")
    public void invalidarListaDeClientes() {
    }

    public List<Persona> buscarPersonasConFiltros(
            String nombre,
            String apellido,
            Identificador identificador,
            String numeroIdentificador,
            Sexo sexo,
            Date fechaNacimiento) {

        Specification<Persona> spec = Specification
                .where(PersonaSpecification.porNombre(nombre))
                .and(PersonaSpecification.porApellido(apellido))
                .and(PersonaSpecification.porIdentificador(identificador))
                .and(PersonaSpecification.porNumeroIdentificador(numeroIdentificador))
                .and(PersonaSpecification.porSexo(sexo))
                .and(PersonaSpecification.porFechaNacimiento(fechaNacimiento));

        List<Persona> personas = personaRepository.findAll(spec);
        personas.forEach(this::enriquecerEmail);
        return personas;
    }

}
