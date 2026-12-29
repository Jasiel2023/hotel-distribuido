package com.hotel.distribuido.usuario_servicio.service;

import com.hotel.distribuido.usuario_servicio.config.PasswordConfig;
import com.hotel.distribuido.usuario_servicio.dto.ActualizarPerfilRequest;
import com.hotel.distribuido.usuario_servicio.dto.ActualizarUsuarioAdminRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarEstadoCuentaRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarRolRequest;
import com.hotel.distribuido.usuario_servicio.dto.CodigoError;
import com.hotel.distribuido.usuario_servicio.dto.CrearUsuarioRequest;
import com.hotel.distribuido.usuario_servicio.dto.UsuarioResponse;
import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Rol;
import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.repository.CuentaRepository;
import com.hotel.distribuido.usuario_servicio.repository.RolRepository;
import com.hotel.distribuido.usuario_servicio.repository.UsuarioRepository;
import jakarta.persistence.OptimisticLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.postgresql.util.PSQLException;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarios;
    private final CuentaRepository cuentas;
    private final RolRepository roles;
    private final PasswordEncoder passwordEncoder;

    public UsuarioService(UsuarioRepository usuarios, CuentaRepository cuentas,
                          RolRepository roles, PasswordEncoder passwordEncoder) {
        this.usuarios = usuarios;
        this.cuentas = cuentas;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
    }

    /** Solo invocable por un adaptador que haya verificado la identidad del actor. */
    @Transactional
    public UsuarioResponse crearUsuario(IdentidadAutenticada actor, CrearUsuarioRequest request) {
        verificarActorParaEscritura(actor, true);
        if (request == null || request.rol() == null) {
            throw error(CodigoError.DATOS_INVALIDOS, "El rol y los datos de usuario son obligatorios");
        }
        String correo = datosValidos(() -> Cuenta.normalizarCorreo(request.correo()));
        validarClave(request.clave());
        if (cuentas.existsByCorreo(correo)) {
            throw error(CodigoError.CORREO_DUPLICADO, "El correo ya existe");
        }
        Rol rol = buscarRol(request.rol());
        Usuario usuario = datosValidos(() -> new Usuario(request.nombre(), request.apellido(), request.cedula(), rol));
        comprobarCedulaLibre(usuario.getCedula(), null);
        new Cuenta(correo, passwordEncoder.encode(request.clave()), usuario);
        guardarUsuario(usuario);
        return respuesta(usuario);
    }

    @Transactional(readOnly = true)
    public UsuarioResponse consultarPorId(IdentidadAutenticada actor, UUID id) {
        Usuario solicitante = verificarActivo(actor);
        if (!solicitante.getId().equals(id) && solicitante.getRol().getNombre() != NombreRol.ADMINISTRADOR) {
            throw error(CodigoError.NO_AUTORIZADO, "No tiene acceso a este usuario");
        }
        return respuesta(buscarUsuario(id));
    }

    @Transactional(readOnly = true)
    public Page<UsuarioResponse> listar(IdentidadAutenticada actor, Pageable pageable) {
        verificarAdministrador(actor);
        if (pageable == null || pageable.isUnpaged() || pageable.getPageSize() > 100) {
            throw error(CodigoError.DATOS_INVALIDOS, "Se requiere paginacion de hasta 100 elementos");
        }
        return usuarios.findAll(pageable).map(this::respuesta);
    }

    @Transactional(readOnly = true)
    public List<NombreRol> consultarRoles(IdentidadAutenticada actor) {
        verificarAdministrador(actor);
        return roles.findAll().stream().map(Rol::getNombre).sorted(Comparator.naturalOrder()).toList();
    }

    @Transactional
    public UsuarioResponse actualizarPerfil(IdentidadAutenticada actor, ActualizarPerfilRequest request) {
        Usuario usuario = verificarActorParaEscritura(actor, false);
        if (request == null) {
            throw error(CodigoError.DATOS_INVALIDOS, "Se requieren los datos del perfil");
        }
        comprobarVersion(request.version(), usuario.getVersion());
        actualizarDatos(usuario, request.nombre(), request.apellido(), request.cedula());
        guardarUsuario(usuario);
        return respuesta(usuario);
    }

    @Transactional
    public UsuarioResponse actualizarUsuarioAdmin(IdentidadAutenticada actor, UUID id,
                                                   ActualizarUsuarioAdminRequest request) {
        Usuario administrador = verificarActorParaEscritura(actor, true);
        Usuario usuario = bloquearDestino(administrador, id);
        if (request == null) {
            throw error(CodigoError.DATOS_INVALIDOS, "Se requieren los datos del usuario");
        }
        comprobarVersion(request.version(), usuario.getVersion());
        actualizarDatos(usuario, request.nombre(), request.apellido(), request.cedula());
        guardarUsuario(usuario);
        return respuesta(usuario);
    }

    @Transactional
    public UsuarioResponse cambiarRol(IdentidadAutenticada actor, UUID id, CambiarRolRequest request) {
        Usuario administrador = verificarActorParaEscritura(actor, true);
        Usuario usuario = bloquearDestino(administrador, id);
        if (request == null || request.rol() == null) {
            throw error(CodigoError.DATOS_INVALIDOS, "El rol es obligatorio");
        }
        comprobarVersion(request.version(), usuario.getVersion());
        NombreRol anterior = usuario.getRol().getNombre();
        verificarReduccionDeAdministradores(usuario, request.rol(), usuario.getCuenta().getEstado());
        usuario.cambiarRol(buscarRol(request.rol()));
        guardarUsuario(usuario);
        return respuesta(usuario);
    }

    @Transactional
    public UsuarioResponse cambiarEstado(IdentidadAutenticada actor, UUID id,
                                         CambiarEstadoCuentaRequest request) {
        Usuario administrador = verificarActorParaEscritura(actor, true);
        Usuario usuario = bloquearDestino(administrador, id);
        if (request == null || request.estado() == null) {
            throw error(CodigoError.DATOS_INVALIDOS, "El estado es obligatorio");
        }
        Cuenta cuenta = usuario.getCuenta();
        comprobarVersion(request.versionCuenta(), cuenta.getVersion());
        verificarReduccionDeAdministradores(usuario, usuario.getRol().getNombre(), request.estado());
        cuenta.cambiarEstado(request.estado());
        guardarCuenta(cuenta);
        return respuesta(usuario);
    }

    private void actualizarDatos(Usuario usuario, String nombre, String apellido, String cedula) {
        String anterior = usuario.getCedula();
        String nueva = datosValidos(() -> Usuario.normalizarCedula(cedula));
        comprobarCedulaLibre(nueva, anterior);
        datosValidos(() -> {
            usuario.actualizarNombre(nombre, apellido);
            usuario.actualizarCedula(nueva);
            return usuario;
        });
    }

    private void comprobarCedulaLibre(String nueva, String anterior) {
        if (nueva != null && !nueva.equals(anterior) && usuarios.existsByCedula(nueva)) {
            throw error(CodigoError.CEDULA_DUPLICADA, "La cedula ya existe");
        }
    }

    private void validarClave(String clave) {
        if (clave == null || clave.length() < 12
                || clave.getBytes(StandardCharsets.UTF_8).length > PasswordConfig.BCRYPT_MAX_BYTES
                || Cuenta.tieneFormatoBcrypt(clave)) {
            throw error(CodigoError.DATOS_INVALIDOS, "La clave no cumple la politica de claves sin procesar");
        }
    }

    private void comprobarVersion(Long esperada, Long actual) {
        if (esperada == null) {
            throw error(CodigoError.DATOS_INVALIDOS, "La version es obligatoria");
        }
        if (!esperada.equals(actual)) {
            throw error(CodigoError.VERSION_DESACTUALIZADA, "El recurso fue modificado por otra operacion");
        }
    }

    private Usuario verificarActivo(IdentidadAutenticada actor) {
        if (actor == null) {
            throw error(CodigoError.NO_AUTORIZADO, "Se requiere identidad autenticada");
        }
        Usuario usuario = usuarios.findById(actor.usuarioId())
                .orElseThrow(() -> error(CodigoError.NO_AUTORIZADO, "Identidad no valida"));
        if (usuario.getCuenta().getEstado() != EstadoCuenta.ACTIVA) {
            throw error(CodigoError.NO_AUTORIZADO, "Cuenta suspendida");
        }
        return usuario;
    }

    private void verificarAdministrador(IdentidadAutenticada actor) {
        if (verificarActivo(actor).getRol().getNombre() != NombreRol.ADMINISTRADOR) {
            throw error(CodigoError.NO_AUTORIZADO, "Se requiere rol administrador");
        }
    }

    /**
     * Orden: rol ADMIN (solo operaciones administrativas), actor Usuario, actor Cuenta,
     * destino Usuario, destino Cuenta. Se conserva hasta el commit, tambien entre instancias.
     */
    private Usuario verificarActorParaEscritura(IdentidadAutenticada actor, boolean administrador) {
        if (actor == null) {
            throw error(CodigoError.NO_AUTORIZADO, "Se requiere identidad autenticada");
        }
        if (administrador) {
            roles.bloquearPorNombre(NombreRol.ADMINISTRADOR)
                    .orElseThrow(() -> error(CodigoError.CONFLICTO_DE_DATOS, "Falta el rol administrador"));
        }
        Usuario usuario = usuarios.bloquearPorId(actor.usuarioId())
                .orElseThrow(() -> error(CodigoError.NO_AUTORIZADO, "Identidad no valida"));
        Cuenta cuenta = cuentas.bloquearPorUsuarioId(usuario.getId())
                .orElseThrow(() -> error(CodigoError.NO_AUTORIZADO, "Identidad no valida"));
        if (cuenta.getEstado() != EstadoCuenta.ACTIVA ||
                (administrador && usuario.getRol().getNombre() != NombreRol.ADMINISTRADOR)) {
            throw error(CodigoError.NO_AUTORIZADO, "No tiene permiso para esta operacion");
        }
        return usuario;
    }

    private Usuario bloquearDestino(Usuario actor, UUID id) {
        if (id == null) {
            throw error(CodigoError.DATOS_INVALIDOS, "El identificador es obligatorio");
        }
        if (actor.getId().equals(id)) {
            return actor;
        }
        Usuario destino = usuarios.bloquearPorId(id)
                .orElseThrow(() -> error(CodigoError.NO_ENCONTRADO, "Usuario no encontrado"));
        cuentas.bloquearPorUsuarioId(id)
                .orElseThrow(() -> error(CodigoError.CONFLICTO_DE_DATOS, "El usuario no tiene cuenta"));
        return destino;
    }

    private void verificarReduccionDeAdministradores(Usuario usuario, NombreRol nuevoRol, EstadoCuenta nuevoEstado) {
        if (usuario.getRol().getNombre() == NombreRol.ADMINISTRADOR
                && usuario.getCuenta().getEstado() == EstadoCuenta.ACTIVA
                && (nuevoRol != NombreRol.ADMINISTRADOR || nuevoEstado != EstadoCuenta.ACTIVA)
                && usuarios.contarPorRolYEstado(NombreRol.ADMINISTRADOR, EstadoCuenta.ACTIVA) <= 1) {
            throw error(CodigoError.ULTIMO_ADMINISTRADOR, "Debe permanecer un administrador activo");
        }
    }

    private Rol buscarRol(NombreRol nombre) {
        return roles.findByNombre(nombre)
                .orElseThrow(() -> error(CodigoError.CONFLICTO_DE_DATOS, "El rol no esta configurado"));
    }

    private Usuario buscarUsuario(UUID id) {
        if (id == null) {
            throw error(CodigoError.DATOS_INVALIDOS, "El identificador es obligatorio");
        }
        return usuarios.findById(id)
                .orElseThrow(() -> error(CodigoError.NO_ENCONTRADO, "Usuario no encontrado"));
    }

    private void guardarUsuario(Usuario usuario) {
        try {
            usuarios.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException e) {
            throw conflictoIntegridad(e);
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException e) {
            throw error(CodigoError.VERSION_DESACTUALIZADA, "El recurso fue modificado por otra operacion");
        }
    }

    private void guardarCuenta(Cuenta cuenta) {
        try {
            cuentas.saveAndFlush(cuenta);
        } catch (DataIntegrityViolationException e) {
            throw conflictoIntegridad(e);
        } catch (ObjectOptimisticLockingFailureException | OptimisticLockException e) {
            throw error(CodigoError.VERSION_DESACTUALIZADA, "El recurso fue modificado por otra operacion");
        }
    }

    private ReglaNegocioException conflictoIntegridad(DataIntegrityViolationException e) {
        // SQLSTATE + nombre estructurado de la restriccion, sin detalles con datos personales.
        for (Throwable causa = e; causa != null; causa = causa.getCause()) {
            if (causa instanceof PSQLException postgres && "23505".equals(postgres.getSQLState())
                    && postgres.getServerErrorMessage() != null) {
                String constraint = postgres.getServerErrorMessage().getConstraint();
                if ("uq_cuentas_correo".equals(constraint)) {
                    return error(CodigoError.CORREO_DUPLICADO, "El correo ya existe");
                }
                if ("uq_usuarios_cedula".equals(constraint)) {
                    return error(CodigoError.CEDULA_DUPLICADA, "La cedula ya existe");
                }
            }
        }
        return error(CodigoError.CONFLICTO_DE_DATOS, "No se pudo guardar por una restriccion de datos");
    }

    private <T> T datosValidos(java.util.function.Supplier<T> accion) {
        try {
            return accion.get();
        } catch (IllegalArgumentException e) {
            throw error(CodigoError.DATOS_INVALIDOS, "Los datos del usuario no son validos");
        }
    }

    private UsuarioResponse respuesta(Usuario usuario) {
        Cuenta cuenta = usuario.getCuenta();
        return new UsuarioResponse(usuario.getId(), usuario.getNombre(), usuario.getApellido(),
                usuario.getCedula(), cuenta.getCorreo(), usuario.getRol().getNombre(), cuenta.getEstado(),
                usuario.getCreadoEn(), usuario.getActualizadoEn(), usuario.getVersion(), cuenta.getVersion());
    }

    private ReglaNegocioException error(CodigoError codigo, String mensaje) {
        return new ReglaNegocioException(codigo, mensaje);
    }
}
