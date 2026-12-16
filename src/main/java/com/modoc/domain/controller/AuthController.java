package com.modoc.domain.controller;

import com.modoc.domain.dto.LoginRequest;
import com.modoc.domain.dto.LoginResponse;
import com.modoc.domain.dto.RegisterRequest;
import com.modoc.domain.entity.User;
import com.modoc.domain.entity.Rol;
import com.modoc.domain.repository.UserRepository;
import com.modoc.domain.security.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@CrossOrigin(origins = {"http://localhost:4200", "http://localhost:3000"})
public class AuthController {
    
    private final UserRepository userRepository;
    private final JwtTokenProvider jwtTokenProvider;
    private final PasswordEncoder passwordEncoder;
    
    public AuthController(
            UserRepository userRepository,
            JwtTokenProvider jwtTokenProvider,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.jwtTokenProvider = jwtTokenProvider;
        this.passwordEncoder = passwordEncoder;
    }
    
    /**
     * POST /auth/login - Autentica usuario y retorna JWT
     */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request) {
        try {
            System.out.println("\n🔍 Intentando login con usuario: " + request.getUsuario());
            
            User user = userRepository.findByUsuario(request.getUsuario())
                    .orElseThrow(() -> {
                        System.out.println("❌ Usuario NO encontrado: " + request.getUsuario());
                        return new RuntimeException("Usuario no encontrado");
                    });
            
            System.out.println("✓ Usuario encontrado: " + user.getUsuario());
            System.out.println("  - Password hash en BD: " + user.getPassword().substring(0, 20) + "...");
            System.out.println("  - Contraseña proporcionada: " + request.getPassword());
            
            if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
                System.out.println("❌ Contraseña NO coincide");
                throw new RuntimeException("Contraseña incorrecta");
            }
            
            System.out.println("✓ Contraseña válida");
            
            if (!user.getActivo()) {
                System.out.println("❌ Usuario inactivo");
                throw new RuntimeException("Usuario inactivo");
            }
            
            System.out.println("✓ Usuario activo");
            
            String token = jwtTokenProvider.generateToken(user.getUsuario(), user.getRol().name());
            System.out.println("✓ JWT generado para: " + user.getUsuario());
            
            return ResponseEntity.ok(LoginResponse.builder()
                    .token(token)
                    .usuario(user.getUsuario())
                    .email(user.getEmail())
                    .rol(user.getRol().name())
                    .build());
        } catch (RuntimeException e) {
            System.out.println("❌ Error en login: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }
    
    /**
     * POST /auth/register - Registra nuevo usuario
     */
    @PostMapping("/register")
    public ResponseEntity<User> register(@RequestBody RegisterRequest request) {
        try {
            if (userRepository.findByUsuario(request.getUsuario()).isPresent()) {
                return ResponseEntity.status(HttpStatus.CONFLICT).build();
            }
            
            User user = User.builder()
                    .usuario(request.getUsuario())
                    .email(request.getEmail())
                    .password(passwordEncoder.encode(request.getPassword()))
                    .rol(request.getRol() != null ? Rol.valueOf(request.getRol()) : Rol.COMPRADOR)
                    .activo(true)
                    .build();
            
            User savedUser = userRepository.save(user);
            return ResponseEntity.status(HttpStatus.CREATED).body(savedUser);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * GET /auth/me - Retorna usuario actual (requiere token)
     */
    @GetMapping("/me")
    public ResponseEntity<User> getCurrentUser(@RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.replace("Bearer ", "");
            String usuario = jwtTokenProvider.getUserFromToken(token);
            
            User user = userRepository.findByUsuario(usuario)
                    .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
            
            return ResponseEntity.ok(user);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }
    
    /**
     * POST /auth/logout - Logout (cliente elimina token)
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.ok().build();
    }
}
