package com.modoc.domain.config;

import com.modoc.domain.security.JwtAuthenticationFilter;
import com.modoc.domain.security.JwtTokenProvider;
import com.modoc.domain.security.RestAccessDeniedHandler;
import com.modoc.domain.security.RestAuthenticationEntryPoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    
    /**
     * Bean JwtAuthenticationFilter para inyectarlo en SecurityFilterChain
     */
    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(JwtTokenProvider tokenProvider) {
        return new JwtAuthenticationFilter(tokenProvider);
    }

    /**
     * Configura la cadena de filtros de seguridad
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authz -> authz
                // Endpoints de auth que requieren autenticación
                .requestMatchers("/auth/me", "/auth/avatar").authenticated()
                // El resto de auth (login, register, logout) es público
                .requestMatchers("/auth/**").permitAll()
                .requestMatchers("/h2-console/**").permitAll()
                // Documentación OpenAPI / Swagger UI pública en todos los entornos
                .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
                // Permite que los errores reales (400, 500...) lleguen al cliente en lugar de convertirse en 403
                .requestMatchers("/error").permitAll()
                // Endpoints con autorización por rol (antes de /api/** genérico)
                .requestMatchers("/api/bitacora/**").hasRole("AUTORIZADOR")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().authenticated()
            )
            // Peticiones sin token (o con token inválido) responden 401 en lugar de 403;
            // 401 y 403 usan el formato de error estándar (ErrorResponse)
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(new RestAuthenticationEntryPoint())
                .accessDeniedHandler(new RestAccessDeniedHandler()))
            .headers(headers -> headers.frameOptions(frame -> frame.disable()))
            // ✅ IMPORTANTE: Agregar el filtro ANTES de cualquier autenticación
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        
        return http.build();
    }
    
    /**
     * Configura CORS para permitir frontend en Docker
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.asList(
            "http://localhost:4200",    // desarrollo Angular
            "http://localhost:3000",    // producción Docker
            "http://localhost:8080"     // mismo servidor
        ));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(Arrays.asList("*"));
        configuration.setAllowCredentials(true);
        // El frontend (otro origen) necesita leer el nombre del archivo de la descarga del PDF
        configuration.setExposedHeaders(List.of("Content-Disposition"));
        configuration.setMaxAge(3600L);
        
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
    
    /**
     * Encriptador de contraseñas
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
