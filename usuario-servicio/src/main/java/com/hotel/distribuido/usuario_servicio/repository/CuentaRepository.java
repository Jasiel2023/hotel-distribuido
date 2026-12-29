package com.hotel.distribuido.usuario_servicio.repository;

import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CuentaRepository extends JpaRepository<Cuenta, UUID> {
    Optional<Cuenta> findByCorreo(String correo);
}
