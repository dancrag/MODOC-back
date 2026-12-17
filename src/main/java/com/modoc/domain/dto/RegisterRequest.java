package com.modoc.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Datos para registrar un usuario nuevo")
public class RegisterRequest {
    @Schema(description = "Nombre de usuario único", example = "danielcruz", requiredMode = Schema.RequiredMode.REQUIRED)
    private String usuario;
    @Schema(description = "Correo electrónico", example = "danielcruz@modoc.com")
    private String email;
    @Schema(description = "Contraseña", example = "secreto123", format = "password", requiredMode = Schema.RequiredMode.REQUIRED)
    private String password;
    @Schema(description = "Rol del usuario; si se omite se asigna COMPRADOR", example = "COMPRADOR",
            allowableValues = {"COMPRADOR", "AUTORIZADOR"}, defaultValue = "COMPRADOR")
    private String rol;
}
