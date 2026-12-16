package com.modoc.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Credenciales para iniciar sesión")
public class LoginRequest {
    @Schema(description = "Nombre de usuario", example = "danielcruz", requiredMode = Schema.RequiredMode.REQUIRED)
    private String usuario;
    @Schema(description = "Contraseña", example = "secreto123", format = "password", requiredMode = Schema.RequiredMode.REQUIRED)
    private String password;
}
