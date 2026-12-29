package com.hotel.distribuido.usuario_servicio.repository;

import com.hotel.distribuido.usuario_servicio.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {
}
