package com.example.aereopuerto.model;


import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.Date;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder

public class Cliente implements Serializable {


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    @Column(nullable = false)
    private String nombre;
    @Column(nullable = false)
    private String apellido;
    @Column(nullable = false)
    private String email;
    @Column(nullable = false)
    private String telefono;
    @Column(nullable = false)
    private Date fecha_nacimiento;
    @Column(nullable = false, unique = true)
    private String DNI_pasaporte;
    @Column(nullable = false)
    private Sexo sexo;

}