package com.hotel.distribuido.usuario_servicio.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, length = 100)
    private String apellido;

    @Column(unique = true, length = 30)
    private String cedula;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rol_id", nullable = false)
    private Rol rol;

    @OneToOne(mappedBy = "usuario", fetch = FetchType.LAZY,
            cascade = {CascadeType.PERSIST, CascadeType.MERGE}, optional = false)
    private Cuenta cuenta;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Version
    @Column(nullable = false)
    private Long version;

    protected Usuario() {
    }

    public Usuario(String nombre, String apellido, String cedula, Rol rol) {
        actualizarNombre(nombre, apellido);
        actualizarCedula(cedula);
        cambiarRol(rol);
    }

    public void actualizarNombre(String nombre, String apellido) {
        this.nombre = textoObligatorio(nombre, "nombre", 100);
        this.apellido = textoObligatorio(apellido, "apellido", 100);
    }

    public void actualizarCedula(String cedula) {
        this.cedula = normalizarCedula(cedula);
    }

    public static String normalizarCedula(String cedula) {
        String normalizada = cedula == null ? null : cedula.trim();
        if (normalizada != null && normalizada.length() > 30) {
            throw new IllegalArgumentException("La cedula supera la longitud maxima");
        }
        return normalizada == null || normalizada.isEmpty() ? null : normalizada;
    }

    public void cambiarRol(Rol rol) {
        if (rol == null) {
            throw new IllegalArgumentException("El rol es obligatorio");
        }
        this.rol = rol;
    }

    void asignarCuenta(Cuenta cuenta) {
        if (cuenta == null || (this.cuenta != null && this.cuenta != cuenta)) {
            throw new IllegalArgumentException("El usuario ya tiene una cuenta");
        }
        this.cuenta = cuenta;
    }

    @PrePersist
    void antesDeCrear() {
        if (cuenta == null) {
            throw new IllegalStateException("El usuario debe tener una cuenta");
        }
        creadoEn = Instant.now();
        actualizadoEn = creadoEn;
    }

    @PreUpdate
    void antesDeActualizar() {
        actualizadoEn = Instant.now();
    }

    private static String textoObligatorio(String valor, String campo, int maximo) {
        if (valor == null || valor.isBlank() || valor.trim().length() > maximo) {
            throw new IllegalArgumentException("Valor invalido para " + campo);
        }
        return valor.trim();
    }

    public UUID getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public String getApellido() {
        return apellido;
    }

    public String getCedula() {
        return cedula;
    }

    public Rol getRol() {
        return rol;
    }

    public Cuenta getCuenta() {
        return cuenta;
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
