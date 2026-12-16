package com.modoc.domain.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Collections;

/**
 * Filtro que valida JWT en cada solicitud
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    
    private static final Logger logger = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private final JwtTokenProvider tokenProvider;
    
    public JwtAuthenticationFilter(JwtTokenProvider tokenProvider) {
        this.tokenProvider = tokenProvider;
    }
    
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        logger.info("🔍 [JwtAuthenticationFilter] Request: " + request.getMethod() + " " + path);
        
        try {
            String jwt = extractTokenFromRequest(request);
            
            if (jwt != null) {
                logger.info("✅ Token encontrado en Authorization header");
                try {
                    Claims claims = tokenProvider.validateToken(jwt);
                    String usuario = claims.getSubject();
                    String rol = claims.get("rol", String.class);
                    
                    logger.info("✅ JWT válido - Usuario: " + usuario + ", Rol: " + rol);
                    
                    UsernamePasswordAuthenticationToken authentication = 
                        new UsernamePasswordAuthenticationToken(
                            usuario,
                            null,
                            Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + rol))
                        );
                    
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    logger.info("✅ Autenticación establecida en SecurityContext");
                } catch (Exception e) {
                    logger.error("❌ Error validando JWT: " + e.getMessage());
                }
            } else {
                logger.debug("⚠️  No hay token en Authorization header");
            }
        } catch (Exception e) {
            logger.error("❌ Error en JwtAuthenticationFilter: " + e.getMessage(), e);
        }
        
        filterChain.doFilter(request, response);
    }
    
    /**
     * Extrae el token del header Authorization
     */
    private String extractTokenFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
