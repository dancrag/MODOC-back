package com.modoc.domain.entity;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Avatares disponibles para el perfil del usuario")
public enum Avatar {
    @Schema(description = "Samurai")
    SAMURAI,
    
    @Schema(description = "Dinosaurio")
    DINOSAURIO,
    
    @Schema(description = "Robot")
    ROBOT,
    
    @Schema(description = "Marinero")
    MARINERO
}
