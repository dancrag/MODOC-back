package com.modoc.domain.service;

import com.modoc.domain.entity.Bitacora;
import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.User;
import com.modoc.domain.repository.BitacoraRepository;
import com.modoc.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BitacoraService {
    private final BitacoraRepository bitacoraRepository;
    private final UserRepository userRepository;

    public void insertarRegistro(String usuario, Orden orden, String actividad){
        Optional<User> optionalUser = userRepository.findByUsuario(usuario);

        User user = optionalUser.orElseGet(() -> User.builder()
                .usuario("anon")
                .email("anon")
                .build());

        Bitacora registro = Bitacora.builder()
                .orden(orden.getFolio())
                .usuario(user.getUsuario())
                .email(user.getEmail())
                .estado(orden.getEstatus())
                .actividad(actividad)
                .build();

        bitacoraRepository.save(registro);
    }
}
