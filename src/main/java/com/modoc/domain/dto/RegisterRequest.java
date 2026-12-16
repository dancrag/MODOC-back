package com.modoc.domain.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegisterRequest {
    private String usuario;
    private String email;
    private String password;
    private String rol;
}
