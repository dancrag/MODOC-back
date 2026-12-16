package com.modoc.domain.dto;

import com.modoc.domain.entity.User;
import lombok.*;

/**
 * Datos públicos de un usuario (nunca incluye la contraseña ni su hash)
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UsuarioResponse {
    private Long id;
    private String usuario;
    private String email;
    private String rol;
    private Boolean activo;

    public static UsuarioResponse from(User user) {
        return UsuarioResponse.builder()
                .id(user.getId())
                .usuario(user.getUsuario())
                .email(user.getEmail())
                .rol(user.getRol() != null ? user.getRol().name() : null)
                .activo(user.getActivo())
                .build();
    }
}
