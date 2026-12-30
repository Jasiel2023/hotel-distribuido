package com.hotel.distribuido.usuario_servicio.repository;

import com.hotel.distribuido.usuario_servicio.model.Usuario;
import com.hotel.distribuido.usuario_servicio.model.EstadoCuenta;
import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> bloquearPorId(@Param("id") UUID id);

    boolean existsByCedula(String cedula);

    @Query("select count(u) from Usuario u join u.cuenta c where u.rol.nombre = :rol and c.estado = :estado")
    long contarPorRolYEstado(@Param("rol") NombreRol rol, @Param("estado") EstadoCuenta estado);
}
