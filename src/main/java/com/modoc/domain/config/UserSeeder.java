package com.modoc.domain.config;

import com.modoc.domain.entity.User;
import com.modoc.domain.entity.Rol;
import com.modoc.domain.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class UserSeeder {
    
    @Bean
    public CommandLineRunner seedUsers(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            // Crear usuario comprador por defecto si no existe
            if (userRepository.findByEmail("danielcruz1im18@gmail.com").isEmpty()) {
                User comprador = User.builder()
                        .usuario("danielcruz")
                        .email("danielcruz1im18@gmail.com")
                        .password(passwordEncoder.encode("password123"))
                        .rol(Rol.COMPRADOR)
                        .activo(true)
                        .build();
                userRepository.save(comprador);
                System.out.println("✓ Usuario comprador creado: danielcruz / danielcruz1im18@gmail.com / password123");
            }
            
            // Crear usuario autorizador por defecto si no existe
            if (userRepository.findByEmail("autorizador@modoc.com").isEmpty()) {
                User autorizador = User.builder()
                        .usuario("autorizador")
                        .email("autorizador@modoc.com")
                        .password(passwordEncoder.encode("password123"))
                        .rol(Rol.AUTORIZADOR)
                        .activo(true)
                        .build();
                userRepository.save(autorizador);
                System.out.println("✓ Usuario autorizador creado: autorizador / autorizador@modoc.com / password123");
            }
        };
    }
}
