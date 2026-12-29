package com.hotel.distribuido.usuario_servicio.controller;

import com.hotel.distribuido.usuario_servicio.dto.ActualizarPerfilRequest;
import com.hotel.distribuido.usuario_servicio.dto.ActualizarUsuarioAdminRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarEstadoCuentaRequest;
import com.hotel.distribuido.usuario_servicio.dto.CambiarRolRequest;
import com.hotel.distribuido.usuario_servicio.dto.CrearUsuarioRequest;
import com.hotel.distribuido.usuario_servicio.dto.UsuarioResponse;
import com.hotel.distribuido.usuario_servicio.security.IdentidadJwtAdapter;
import com.hotel.distribuido.usuario_servicio.service.IdentidadAutenticada;
import com.hotel.distribuido.usuario_servicio.service.UsuarioService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService usuarios;
    private final IdentidadJwtAdapter identidad;

    public UsuarioController(UsuarioService usuarios, IdentidadJwtAdapter identidad) {
        this.usuarios = usuarios;
        this.identidad = identidad;
    }

    @GetMapping("/me")
    public UsuarioResponse miPerfil() {
        IdentidadAutenticada actor = identidad.actual();
        return usuarios.consultarPorId(actor, actor.usuarioId());
    }

    @PatchMapping("/me")
    public UsuarioResponse actualizarMiPerfil(@Valid @RequestBody ActualizarPerfilRequest request) {
        return usuarios.actualizarPerfil(identidad.actual(), request);
    }

    @GetMapping("/{id}")
    public UsuarioResponse consultar(@PathVariable UUID id) {
        return usuarios.consultarPorId(identidad.actual(), id);
    }

    @GetMapping
    public Page<UsuarioResponse> listar(@RequestParam(defaultValue = "0") @Min(0) int page,
                                        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return usuarios.listar(identidad.actual(), PageRequest.of(page, size, Sort.by("id")));
    }

    @PostMapping
    public ResponseEntity<UsuarioResponse> crear(@Valid @RequestBody CrearUsuarioRequest request) {
        UsuarioResponse creado = usuarios.crearUsuario(identidad.actual(), request);
        return ResponseEntity.created(URI.create("/api/usuarios/" + creado.id())).body(creado);
    }

    @PatchMapping("/{id}")
    public UsuarioResponse actualizar(@PathVariable UUID id,
                                      @Valid @RequestBody ActualizarUsuarioAdminRequest request) {
        return usuarios.actualizarUsuarioAdmin(identidad.actual(), id, request);
    }

    @PatchMapping("/{id}/rol")
    public UsuarioResponse cambiarRol(@PathVariable UUID id,
                                      @Valid @RequestBody CambiarRolRequest request) {
        return usuarios.cambiarRol(identidad.actual(), id, request);
    }

    @PatchMapping("/{id}/estado")
    public UsuarioResponse cambiarEstado(@PathVariable UUID id,
                                         @Valid @RequestBody CambiarEstadoCuentaRequest request) {
        return usuarios.cambiarEstado(identidad.actual(), id, request);
    }
}
