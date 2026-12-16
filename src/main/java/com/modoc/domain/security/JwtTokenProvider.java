package com.modoc.domain.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtTokenProvider {
    
    @Value("${jwt.secret:modoc-super-secret-key-para-desarrollo-y-testing-no-usar-en-produccion-clave-larga-asegurada}")
    private String secretKey;
    
    @Value("${jwt.expiration:86400000}")
    private long expirationTime;
    
    /**
     * Genera un JWT con el usuario y rol
     */
    public String generateToken(String usuario, String rol) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationTime);
        
        return Jwts.builder()
                .subject(usuario)
                .claim("rol", rol)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS512)
                .compact();
    }
    
    /**
     * Valida y extrae claims del token
     */
    public Claims validateToken(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8)))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (Exception e) {
            throw new RuntimeException("Token JWT inválido: " + e.getMessage());
        }
    }
    
    /**
     * Extrae usuario del token
     */
    public String getUserFromToken(String token) {
        return validateToken(token).getSubject();
    }
    
    /**
     * Extrae rol del token
     */
    public String getRolFromToken(String token) {
        return validateToken(token).get("rol", String.class);
    }
}
