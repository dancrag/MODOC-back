package com.modoc.domain.dto;

import com.modoc.domain.entity.Avatar;
import com.modoc.domain.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

/**
 * Datos públicos de un usuario (nunca incluye la contraseña ni su hash)
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Datos públicos de un usuario (sin contraseña)")
public class UsuarioResponse {
    @Schema(description = "Identificador del usuario", example = "1")
    private Long id;
    @Schema(description = "Nombre de usuario", example = "danielcruz")
    private String usuario;
    @Schema(description = "Correo electrónico", example = "danielcruz@modoc.com")
    private String email;
    @Schema(description = "Rol del usuario", example = "COMPRADOR", allowableValues = {"COMPRADOR", "AUTORIZADOR"})
    private String rol;
    @Schema(description = "Indica si el usuario puede iniciar sesión", example = "true")
    private Boolean activo;
    @Schema(description = "Avatar del usuario", example = "ROBOT",
            allowableValues = {"HOMBRE_BIGOTE", "DINOSAURIO_LENTES", "ROBOT", "PINGUINO_TATUAJES"})
    private Avatar avatar;

    public static UsuarioResponse from(User user) {
        return UsuarioResponse.builder()
                .id(user.getId())
                .usuario(user.getUsuario())
                .email(user.getEmail())
                .rol(user.getRol() != null ? user.getRol().name() : null)
                .activo(user.getActivo())
                .avatar(user.getAvatar())
                .build();
    }
}
