package com.modoc.domain.entity;

public enum EstatusOrden {
    BORRADOR,     // Estado inicial / Edición
    ENVIADA,      // Pendiente de revisión
    RECHAZADA,    // Rechazo con motivo
    APROBADA      // Estado final
}
