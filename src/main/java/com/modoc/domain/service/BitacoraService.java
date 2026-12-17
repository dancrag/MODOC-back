package com.modoc.domain.service;

import com.modoc.domain.entity.Bitacora;
import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.TipoOperacion;
import com.modoc.domain.entity.User;
import com.modoc.domain.repository.BitacoraRepository;
import com.modoc.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BitacoraService {

    /** Tamaño de página cuando el cliente no lo indica. */
    public static final int TAMANO_PAGINA_POR_DEFECTO = 10;
    /** Tamaño de página máximo: los valores mayores se limitan a este. */
    public static final int TAMANO_PAGINA_MAXIMO = 100;

    /** Más recientes primero; el id desempata para que el orden entre páginas sea estable. */
    private static final Sort RECIENTES = Sort.by(Sort.Order.desc("fechaActividad"), Sort.Order.desc("id"));

    private final BitacoraRepository bitacoraRepository;
    private final UserRepository userRepository;

    /**
     * Registra una operación sobre la orden. Toma de la orden su id, folio y estatus actual (estadoNuevo),
     * por lo que debe llamarse con la orden ya persistida (id asignado) y con el estatus resultante aplicado.
     *
     * @param estadoAnterior estatus antes de la operación (null en CREACION)
     * @param detalle        información adicional opcional (ej: motivo de rechazo)
     */
    public void insertarRegistro(String usuario, Orden orden, TipoOperacion operacion,
                                 EstatusOrden estadoAnterior, String detalle) {
        Optional<User> optionalUser = usuario == null ? Optional.empty() : userRepository.findByUsuario(usuario);

        User user = optionalUser.orElseGet(() -> User.builder()
                .usuario("anon")
                .email("anon")
                .build());

        Bitacora registro = Bitacora.builder()
                .ordenId(orden.getId())
                .folio(orden.getFolio())
                .usuario(user.getUsuario())
                .email(user.getEmail())
                .operacion(operacion)
                .estadoAnterior(estadoAnterior)
                .estadoNuevo(orden.getEstatus())
                .detalle(detalle)
                .build();

        bitacoraRepository.save(registro);
    }

    /**
     * Busca registros paginados y filtrados en la base de datos, más recientes primero.
     * El controlador valida page &gt;= 0 y size &gt;= 1; aquí size se limita a TAMANO_PAGINA_MAXIMO.
     */
    @Transactional(readOnly = true)
    public Page<Bitacora> buscar(String folio, String email, TipoOperacion operacion,
                                 Instant fechaDesde, Instant fechaHasta, int page, int size) {
        PageRequest pagina = PageRequest.of(page, Math.min(size, TAMANO_PAGINA_MAXIMO), RECIENTES);
        return bitacoraRepository.findAll(
                BitacoraRepository.conFiltros(folio, email, operacion, fechaDesde, fechaHasta), pagina);
    }
}
