package com.modoc.domain.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

@Entity
@Table(name = "usuarios")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(unique = true, nullable = false, length = 100)
    @NotBlank(message = "Usuario es obligatorio")
    private String usuario;
    
    @Column(nullable = false, length = 100)
    @NotBlank(message = "Email es obligatorio")
    @Email(message = "Email debe ser válido")
    private String email;
    
    @Column(nullable = false)
    @NotBlank(message = "Contraseña es obligatoria")
    private String password;
    
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @NotNull(message = "Rol es obligatorio")
    private Rol rol;
    
    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = true;
    
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Avatar avatar;
}
