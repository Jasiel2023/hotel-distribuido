package com.hotel.distribuido.usuario_servicio.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Entity
@Table(name = "cuentas")
public class Cuenta {

    private static final Pattern FORMATO_BCRYPT = Pattern.compile("^\\$2[aby]\\$[0-9]{2}\\$[./A-Za-z0-9]{53}$");

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 254)
    private String correo;

    @Column(name = "clave_hash", nullable = false, length = 255)
    private String claveHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCuenta estado;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, unique = true)
    private Usuario usuario;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Version
    @Column(nullable = false)
    private Long version;

    protected Cuenta() {
    }

    // Este constructor recibe un hash BCrypt, nunca una contraseña sin procesar.
    public Cuenta(String correo, String claveHash, Usuario usuario) {
        actualizarCorreo(correo);
        actualizarClaveHash(claveHash);
        if (usuario == null) {
            throw new IllegalArgumentException("El usuario es obligatorio");
        }
        this.usuario = usuario;
        this.estado = EstadoCuenta.ACTIVA;
        usuario.asignarCuenta(this);
    }

    public void actualizarCorreo(String correo) {
        this.correo = normalizarCorreo(correo);
    }

    public static String normalizarCorreo(String correo) {
        if (correo == null || correo.isBlank()) {
            throw new IllegalArgumentException("El correo es obligatorio");
        }
        String normalizado = correo.trim().toLowerCase(Locale.ROOT);
        if (normalizado.length() > 254 || !normalizado.contains("@")) {
            throw new IllegalArgumentException("El correo es invalido");
        }
        return normalizado;
    }

    public void actualizarClaveHash(String claveHash) {
        if (!tieneFormatoBcrypt(claveHash)) {
            throw new IllegalArgumentException("Se requiere un hash BCrypt valido en formato");
        }
        this.claveHash = claveHash;
    }

    public static boolean tieneFormatoBcrypt(String valor) {
        return valor != null && FORMATO_BCRYPT.matcher(valor).matches();
    }

    public void cambiarEstado(EstadoCuenta estado) {
        if (estado == null) {
            throw new IllegalArgumentException("El estado es obligatorio");
        }
        this.estado = estado;
    }

    @PrePersist
    void antesDeCrear() {
        creadoEn = Instant.now();
        actualizadoEn = creadoEn;
    }

    @PreUpdate
    void antesDeActualizar() {
        actualizadoEn = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getCorreo() {
        return correo;
    }

    public String getClaveHash() {
        return claveHash;
    }

    public EstadoCuenta getEstado() {
        return estado;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Instant getActualizadoEn() {
        return actualizadoEn;
    }

    public Long getVersion() {
        return version;
    }
}
