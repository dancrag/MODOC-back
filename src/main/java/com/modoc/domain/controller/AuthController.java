package com.modoc.domain.controller;

import com.modoc.domain.dto.ErrorResponse;
import com.modoc.domain.dto.AvatarRequest;
import com.modoc.domain.dto.LoginRequest;
import com.modoc.domain.dto.LoginResponse;
import com.modoc.domain.dto.RegisterRequest;
import com.modoc.domain.dto.UsuarioResponse;
import com.modoc.domain.config.OpenApiConfig;
import com.modoc.domain.entity.User;
import com.modoc.domain.entity.Rol;
import com.modoc.domain.exception.ApiException;
import com.modoc.domain.repository.UserRepository;
import com.modoc.domain.security.JwtTokenProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@CrossOrigin(origins = {"http://localhost:4200", "http://localhost:3000"})
@Tag(name = "Autenticación", description = "Inicio de sesión, registro y usuario actual (JWT)")
public class AuthController {

    static final String LOGIN_FALLIDO = "Usuario o contraseña incorrectos";
    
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
    @Operation(summary = "Iniciar sesión",
            description = "Valida usuario y contraseña y devuelve un token JWT. Usa ese token en Authorize "
                    + "(o en la cabecera Authorization: Bearer <token>) para llamar a /api/**.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Credenciales válidas; se devuelve el token",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = LoginResponse.class))),
            @ApiResponse(responseCode = "400", description = "El cuerpo de la petición no es un JSON válido",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Credenciales inválidas (usuario inexistente, contraseña incorrecta o usuario inactivo); "
                    + "el mensaje es siempre \"Usuario o contraseña incorrectos\"",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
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
                    .avatar(user.getAvatar())
                    .build());
        } catch (RuntimeException e) {
            System.out.println("❌ Error en login: " + e.getMessage());
            // Mismo mensaje para usuario inexistente, contraseña incorrecta o inactivo (no revela qué falló)
            throw new ApiException(HttpStatus.UNAUTHORIZED, LOGIN_FALLIDO);
        }
    }
    
    /**
     * POST /auth/register - Registra nuevo usuario
     */
    @Operation(summary = "Registrar usuario",
            description = "Crea un usuario activo. Si no se indica rol se asigna COMPRADOR.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Usuario creado (sin contraseña en la respuesta)",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = UsuarioResponse.class))),
            @ApiResponse(responseCode = "400", description = "Datos inválidos (p. ej. rol desconocido) o JSON mal formado", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "El nombre de usuario ya existe", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping("/register")
    public ResponseEntity<UsuarioResponse> register(@RequestBody RegisterRequest request) {
        try {
            if (userRepository.findByUsuario(request.getUsuario()).isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "El nombre de usuario ya existe");
            }
            
            User user = User.builder()
                    .usuario(request.getUsuario())
                    .email(request.getEmail())
                    .password(passwordEncoder.encode(request.getPassword()))
                    .rol(rolSolicitado(request.getRol()))
                    .activo(true)
                    .build();
            
            User savedUser = userRepository.save(user);
            return ResponseEntity.status(HttpStatus.CREATED).body(UsuarioResponse.from(savedUser));
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Datos de registro inválidos");
        }
    }

    private static Rol rolSolicitado(String rol) {
        if (rol == null) {
            return Rol.COMPRADOR;
        }
        try {
            return Rol.valueOf(rol);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Rol no válido. Valores permitidos: "
                    + java.util.Arrays.stream(Rol.values()).map(Enum::name)
                            .collect(java.util.stream.Collectors.joining(", ")));
        }
    }
    
    /**
     * GET /auth/me - Retorna usuario actual (requiere token)
     */
    @Operation(summary = "Usuario actual",
            description = "Devuelve los datos públicos del usuario dueño del token enviado en Authorization: Bearer <token>.",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Usuario autenticado",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = UsuarioResponse.class))),
            @ApiResponse(responseCode = "400", description = "Falta la cabecera Authorization", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token inválido o usuario inexistente", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/me")
    public ResponseEntity<UsuarioResponse> getCurrentUser(
            @Parameter(hidden = true) @RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.replace("Bearer ", "");
            String usuario = jwtTokenProvider.getUserFromToken(token);
            
            User user = userRepository.findByUsuario(usuario)
                    .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
            
            return ResponseEntity.ok(UsuarioResponse.from(user));
        } catch (Exception e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Token inválido o expirado");
        }
    }
    
    /**
     * PUT /auth/avatar - Cambia el avatar del usuario autenticado
     */
    @Operation(summary = "Cambiar avatar",
            description = "Actualiza el avatar del usuario dueño del token.",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Avatar actualizado",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = UsuarioResponse.class))),
            @ApiResponse(responseCode = "400", description = "Avatar no válido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/avatar")
    public ResponseEntity<UsuarioResponse> updateAvatar(
            @Parameter(hidden = true) @RequestHeader("Authorization") String authHeader,
            @RequestBody AvatarRequest request) {
        try {
            String token = authHeader.replace("Bearer ", "");
            String usuario = jwtTokenProvider.getUserFromToken(token);
            
            User user = userRepository.findByUsuario(usuario)
                    .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
            
            user.setAvatar(request.getAvatar());
            User updated = userRepository.save(user);
            
            return ResponseEntity.ok(UsuarioResponse.from(updated));
        } catch (Exception e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Token inválido o expirado");
        }
    }

    /**
     * POST /auth/logout - Logout (cliente elimina token)
     */
    @Operation(summary = "Cerrar sesión",
            description = "No invalida el token en el servidor: el cliente debe descartarlo.")
    @ApiResponse(responseCode = "200", description = "Sesión cerrada", content = @Content)
    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.ok().build();
    }
}
