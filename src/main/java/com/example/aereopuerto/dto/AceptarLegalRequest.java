package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AceptarLegalRequest {
    private Integer versionTerminos;
    private Integer versionPrivacidad;
}
