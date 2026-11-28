package com.hoteles.gestion.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Registro de llegada de un huésped (flujo de recepción). Nace "Pendiente de pago" y en ese momento empieza a contar
 * el tiempo de estancia. El recepcionista lo encuentra por su {@code codigo} (LLG-XXXXX), asigna una habitación
 * disponible y lista (se crea la {@link Reservacion} de origen Recepción), registra el pago, hace el check-in y el
 * check-out. La reservación vinculada es la que alimenta ocupación, ingresos y reportes.
 */
@Entity
@Table(name = "registro_huesped",
        uniqueConstraints = @UniqueConstraint(name = "uk_registro_codigo", columnNames = "codigo"),
        indexes = {
                @Index(name = "ix_registro_estado", columnList = "estado"),
                @Index(name = "ix_registro_correo", columnList = "correo_huesped")
        })
public class RegistroHuesped {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_registro")
    private Long id;

    /** Código corto que el huésped muestra en recepción (por ejemplo LLG-7K2M9). */
    @Column(nullable = false, length = 20)
    private String codigo;

    /** Cuenta del huésped (null si la recepción lo registró sin cuenta). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario")
    private Usuario usuario;

    @Column(name = "nombre_huesped", nullable = false, length = 120)
    private String nombreHuesped;

    @Column(name = "correo_huesped", nullable = false, length = 120)
    private String correoHuesped;

    @Column(name = "telefono_huesped", length = 20)
    private String telefonoHuesped;

    /** Empresa (huésped corporativo), opcional. */
    @Column(length = 120)
    private String empresa;

    @Column(nullable = false)
    private Integer huespedes;

    /** Noches solicitadas; con la fecha de registro definen la salida prevista. */
    @Column(nullable = false)
    private Integer noches;

    /** Sucursal a la que llega. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_hotel")
    private Hotel hotel;

    /** Tipo de habitación que pidió (opcional; el recepcionista puede asignar otro). */
    @Column(name = "tipo_solicitado", length = 60)
    private String tipoSolicitado;

    @Convert(converter = EstadoHuespedConverter.class)
    @Column(nullable = false, length = 20)
    private EstadoHuesped estado = EstadoHuesped.PENDIENTE_PAGO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrigenRegistro origen = OrigenRegistro.AUTORREGISTRO;

    /** Habitación asignada por recepción. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_habitacion")
    private Habitacion habitacion;

    /** Reservación creada al asignar la habitación (origen Recepción). */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_reservacion")
    private Reservacion reservacion;

    /** Recepcionista que atendió (asignación / pago / check-in). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_atendio")
    private Usuario atendidoPor;

    @Column(name = "metodo_pago", length = 30)
    private String metodoPago;

    @Column(name = "referencia_pago", length = 60)
    private String referenciaPago;

    @Column(name = "monto_pagado", precision = 12, scale = 2)
    private BigDecimal montoPagado;

    @Column(length = 300)
    private String notas;

    /** Inicio del tiempo de estancia: el registro. */
    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro;

    /** Si no paga antes de esta hora el registro expira y la habitación se libera. */
    @Column(name = "limite_pago")
    private LocalDateTime limitePago;

    @Column(name = "fecha_asignacion")
    private LocalDateTime fechaAsignacion;

    @Column(name = "fecha_pago")
    private LocalDateTime fechaPago;

    @Column(name = "fecha_check_in")
    private LocalDateTime fechaCheckIn;

    @Column(name = "fecha_check_out")
    private LocalDateTime fechaCheckOut;

    @Column(name = "fecha_cancelacion")
    private LocalDateTime fechaCancelacion;

    /** Salida prevista: día del registro + noches solicitadas. */
    public LocalDate getSalidaPrevista() {
        return fechaRegistro == null || noches == null ? null : fechaRegistro.toLocalDate().plusDays(noches);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public String getNombreHuesped() { return nombreHuesped; }
    public void setNombreHuesped(String nombreHuesped) { this.nombreHuesped = nombreHuesped; }
    public String getCorreoHuesped() { return correoHuesped; }
    public void setCorreoHuesped(String correoHuesped) { this.correoHuesped = correoHuesped; }
    public String getTelefonoHuesped() { return telefonoHuesped; }
    public void setTelefonoHuesped(String telefonoHuesped) { this.telefonoHuesped = telefonoHuesped; }
    public String getEmpresa() { return empresa; }
    public void setEmpresa(String empresa) { this.empresa = empresa; }
    public Integer getHuespedes() { return huespedes; }
    public void setHuespedes(Integer huespedes) { this.huespedes = huespedes; }
    public Integer getNoches() { return noches; }
    public void setNoches(Integer noches) { this.noches = noches; }
    public Hotel getHotel() { return hotel; }
    public void setHotel(Hotel hotel) { this.hotel = hotel; }
    public String getTipoSolicitado() { return tipoSolicitado; }
    public void setTipoSolicitado(String tipoSolicitado) { this.tipoSolicitado = tipoSolicitado; }
    public EstadoHuesped getEstado() { return estado; }
    public void setEstado(EstadoHuesped estado) { this.estado = estado; }
    public OrigenRegistro getOrigen() { return origen; }
    public void setOrigen(OrigenRegistro origen) { this.origen = origen; }
    public Habitacion getHabitacion() { return habitacion; }
    public void setHabitacion(Habitacion habitacion) { this.habitacion = habitacion; }
    public Reservacion getReservacion() { return reservacion; }
    public void setReservacion(Reservacion reservacion) { this.reservacion = reservacion; }
    public Usuario getAtendidoPor() { return atendidoPor; }
    public void setAtendidoPor(Usuario atendidoPor) { this.atendidoPor = atendidoPor; }
    public String getMetodoPago() { return metodoPago; }
    public void setMetodoPago(String metodoPago) { this.metodoPago = metodoPago; }
    public String getReferenciaPago() { return referenciaPago; }
    public void setReferenciaPago(String referenciaPago) { this.referenciaPago = referenciaPago; }
    public BigDecimal getMontoPagado() { return montoPagado; }
    public void setMontoPagado(BigDecimal montoPagado) { this.montoPagado = montoPagado; }
    public String getNotas() { return notas; }
    public void setNotas(String notas) { this.notas = notas; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }
    public LocalDateTime getLimitePago() { return limitePago; }
    public void setLimitePago(LocalDateTime limitePago) { this.limitePago = limitePago; }
    public LocalDateTime getFechaAsignacion() { return fechaAsignacion; }
    public void setFechaAsignacion(LocalDateTime fechaAsignacion) { this.fechaAsignacion = fechaAsignacion; }
    public LocalDateTime getFechaPago() { return fechaPago; }
    public void setFechaPago(LocalDateTime fechaPago) { this.fechaPago = fechaPago; }
    public LocalDateTime getFechaCheckIn() { return fechaCheckIn; }
    public void setFechaCheckIn(LocalDateTime fechaCheckIn) { this.fechaCheckIn = fechaCheckIn; }
    public LocalDateTime getFechaCheckOut() { return fechaCheckOut; }
    public void setFechaCheckOut(LocalDateTime fechaCheckOut) { this.fechaCheckOut = fechaCheckOut; }
    public LocalDateTime getFechaCancelacion() { return fechaCancelacion; }
    public void setFechaCancelacion(LocalDateTime fechaCancelacion) { this.fechaCancelacion = fechaCancelacion; }
}
