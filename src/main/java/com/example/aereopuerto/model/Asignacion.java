package com.example.aereopuerto.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder

public class Asignacion implements Serializable {


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Vuelo vuelo;
    @Column(nullable = false)
    private Empleado empleado;
    @Column(nullable = false)
    private RolEmpleado rolEmpleado;





}