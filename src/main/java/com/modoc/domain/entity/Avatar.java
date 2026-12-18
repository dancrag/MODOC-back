package com.modoc.domain.entity;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Avatares disponibles para el perfil del usuario")
public enum Avatar {
    @Schema(description = "Hombre con bigote")
    HOMBRE_BIGOTE,
    
    @Schema(description = "Dinosaurio con lentes")
    DINOSAURIO_LENTES,
    
    @Schema(description = "Robot")
    ROBOT,
    
    @Schema(description = "Pingüino con tatuajes")
    PINGUINO_TATUAJES
}
