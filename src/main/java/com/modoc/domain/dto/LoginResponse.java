package com.modoc.domain.dto;

import com.modoc.domain.entity.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Resultado de un inicio de sesión correcto")
public class LoginResponse {
    @Schema(description = "Token JWT para la cabecera Authorization: Bearer <token>",
            example = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJkYW5pZWxjcnV6In0.firma")
    private String token;
    @Schema(description = "Nombre de usuario", example = "danielcruz")
    private String usuario;
    @Schema(description = "Correo electrónico", example = "danielcruz@modoc.com")
    private String email;
    @Schema(description = "Rol del usuario", example = "COMPRADOR", allowableValues = {"COMPRADOR", "AUTORIZADOR"})
    private String rol;
    @Schema(description = "Avatar del usuario", example = "ROBOT",
            allowableValues = {"HOMBRE_BIGOTE", "DINOSAURIO_LENTES", "ROBOT", "PINGUINO_TATUAJES"})
    private Avatar avatar;
}
