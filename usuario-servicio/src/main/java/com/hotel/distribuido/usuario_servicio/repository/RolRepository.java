package com.hotel.distribuido.usuario_servicio.repository;

import com.hotel.distribuido.usuario_servicio.model.NombreRol;
import com.hotel.distribuido.usuario_servicio.model.Rol;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RolRepository extends JpaRepository<Rol, Long> {
    Optional<Rol> findByNombre(NombreRol nombre);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Rol r where r.nombre = :nombre")
    Optional<Rol> bloquearPorNombre(@Param("nombre") NombreRol nombre);
}
