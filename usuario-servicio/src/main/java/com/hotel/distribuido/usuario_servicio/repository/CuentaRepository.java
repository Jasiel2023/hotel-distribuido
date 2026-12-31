package com.hotel.distribuido.usuario_servicio.repository;

import com.hotel.distribuido.usuario_servicio.model.Cuenta;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CuentaRepository extends JpaRepository<Cuenta, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cuenta c where c.usuario.id = :usuarioId")
    Optional<Cuenta> bloquearPorUsuarioId(@Param("usuarioId") UUID usuarioId);

    Optional<Cuenta> findByCorreo(String correo);

    // Escalares: no deja una Cuenta antigua gestionada antes de tomar el bloqueo.
    @Query("select c.id as cuentaId, c.usuario.id as usuarioId, c.claveHash as claveHash "
            + "from Cuenta c where c.correo = :correo")
    Optional<CredencialesLogin> buscarCredencialesPorCorreo(@Param("correo") String correo);

    interface CredencialesLogin {
        UUID getCuentaId();
        UUID getUsuarioId();
        String getClaveHash();
    }

    boolean existsByCorreo(String correo);
}
