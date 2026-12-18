package com.modoc.domain.dto;

import com.modoc.domain.entity.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Solicitud de cambio de avatar")
public class AvatarRequest {
    @NotNull(message = "Avatar es obligatorio")
    @Schema(description = "Nuevo avatar", example = "ROBOT", requiredMode = Schema.RequiredMode.REQUIRED,
            allowableValues = {"HOMBRE_BIGOTE", "DINOSAURIO_LENTES", "ROBOT", "PINGUINO_TATUAJES"})
    private Avatar avatar;
}
