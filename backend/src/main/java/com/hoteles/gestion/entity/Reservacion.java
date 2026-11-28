package com.hoteles.gestion.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Reservación de una habitación para un rango de fechas.
 * Regla clave: dos reservaciones confirmadas de la misma habitación no pueden traslaparse.
 * La fecha de salida es exclusiva (el huésped sale ese día y la habitación puede reservarse desde ese mismo día).
 * Una reservación "Pendiente de pago" bloquea la habitación solo hasta {@code retencionExpira} (evita el overbooking
 * mientras el huésped paga con Stripe).
 */
@Entity
@Table(name = "reservacion",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_reservacion_folio", columnNames = "folio"),
                @UniqueConstraint(name = "uk_reservacion_confirmacion", columnNames = "codigo_confirmacion")
        },
        indexes = @Index(name = "ix_reservacion_habitacion_fechas", columnList = "id_habitacion, fecha_entrada, fecha_salida"))
public class Reservacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_reservacion")
    private Long id;

    @Column(nullable = false, length = 20)
    private String folio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_habitacion", nullable = false)
    private Habitacion habitacion;

    /** Cuenta que hizo la reservación (huésped, administrador o el huésped a través de la IA). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario")
    private Usuario usuario;

    @Column(name = "nombre_huesped", nullable = false, length = 120)
    private String nombreHuesped;

    @Column(name = "correo_huesped", nullable = false, length = 120)
    private String correoHuesped;

    @Column(name = "telefono_huesped", length = 20)
    private String telefonoHuesped;

    @Column(nullable = false)
    private Integer huespedes;

    @Column(name = "fecha_entrada", nullable = false)
    private LocalDate fechaEntrada;

    @Column(name = "fecha_salida", nullable = false)
    private LocalDate fechaSalida;

    @Column(nullable = false)
    private Integer noches;

    @Column(name = "precio_noche", nullable = false, precision = 10, scale = 2)
    private BigDecimal precioNoche;

    /** Tarifa × noches, sin impuestos (ingreso por habitación). Null en reservaciones antiguas (= total). */
    @Column(precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** IVA + ISH. Null en reservaciones antiguas (= 0). */
    @Column(precision = 12, scale = 2)
    private BigDecimal impuestos;

    /** Precio final que paga el huésped (subtotal + impuestos). */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    /** Código único que se entrega cuando la reservación queda Confirmada (pago aprobado o confirmación del admin). */
    @Column(name = "codigo_confirmacion", length = 20)
    private String codigoConfirmacion;

    /** Hasta cuándo se retiene la habitación mientras se paga (solo en Pendiente de pago). */
    @Column(name = "retencion_expira")
    private LocalDateTime retencionExpira;

    @Column(name = "fecha_confirmacion")
    private LocalDateTime fechaConfirmacion;

    @Column(name = "fecha_check_in")
    private LocalDateTime fechaCheckIn;

    @Column(name = "fecha_check_out")
    private LocalDateTime fechaCheckOut;

    @Column(name = "fecha_cancelacion")
    private LocalDateTime fechaCancelacion;

    @Convert(converter = EstadoReservacionConverter.class)
    @Column(nullable = false, length = 20)
    private EstadoReservacion estado = EstadoReservacion.CONFIRMADA;

    @Convert(converter = OrigenReservacionConverter.class)
    @Column(nullable = false, length = 20)
    private OrigenReservacion origen = OrigenReservacion.MANUAL;

    @Column(length = 300)
    private String notas;

    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFolio() { return folio; }
    public void setFolio(String folio) { this.folio = folio; }
    public Habitacion getHabitacion() { return habitacion; }
    public void setHabitacion(Habitacion habitacion) { this.habitacion = habitacion; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
    public String getNombreHuesped() { return nombreHuesped; }
    public void setNombreHuesped(String nombreHuesped) { this.nombreHuesped = nombreHuesped; }
    public String getCorreoHuesped() { return correoHuesped; }
    public void setCorreoHuesped(String correoHuesped) { this.correoHuesped = correoHuesped; }
    public String getTelefonoHuesped() { return telefonoHuesped; }
    public void setTelefonoHuesped(String telefonoHuesped) { this.telefonoHuesped = telefonoHuesped; }
    public Integer getHuespedes() { return huespedes; }
    public void setHuespedes(Integer huespedes) { this.huespedes = huespedes; }
    public LocalDate getFechaEntrada() { return fechaEntrada; }
    public void setFechaEntrada(LocalDate fechaEntrada) { this.fechaEntrada = fechaEntrada; }
    public LocalDate getFechaSalida() { return fechaSalida; }
    public void setFechaSalida(LocalDate fechaSalida) { this.fechaSalida = fechaSalida; }
    public Integer getNoches() { return noches; }
    public void setNoches(Integer noches) { this.noches = noches; }
    public BigDecimal getPrecioNoche() { return precioNoche; }
    public void setPrecioNoche(BigDecimal precioNoche) { this.precioNoche = precioNoche; }
    /** Subtotal sin impuestos; para reservaciones anteriores a los impuestos devuelve el total. */
    public BigDecimal getSubtotalEfectivo() { return subtotal != null ? subtotal : total; }
    public BigDecimal getImpuestosEfectivos() { return impuestos != null ? impuestos : BigDecimal.ZERO; }
    public BigDecimal getSubtotal() { return subtotal; }
    public void setSubtotal(BigDecimal subtotal) { this.subtotal = subtotal; }
    public BigDecimal getImpuestos() { return impuestos; }
    public void setImpuestos(BigDecimal impuestos) { this.impuestos = impuestos; }
    public String getCodigoConfirmacion() { return codigoConfirmacion; }
    public void setCodigoConfirmacion(String codigoConfirmacion) { this.codigoConfirmacion = codigoConfirmacion; }
    public LocalDateTime getRetencionExpira() { return retencionExpira; }
    public void setRetencionExpira(LocalDateTime retencionExpira) { this.retencionExpira = retencionExpira; }
    public LocalDateTime getFechaConfirmacion() { return fechaConfirmacion; }
    public void setFechaConfirmacion(LocalDateTime fechaConfirmacion) { this.fechaConfirmacion = fechaConfirmacion; }
    public LocalDateTime getFechaCheckIn() { return fechaCheckIn; }
    public void setFechaCheckIn(LocalDateTime fechaCheckIn) { this.fechaCheckIn = fechaCheckIn; }
    public LocalDateTime getFechaCheckOut() { return fechaCheckOut; }
    public void setFechaCheckOut(LocalDateTime fechaCheckOut) { this.fechaCheckOut = fechaCheckOut; }
    public LocalDateTime getFechaCancelacion() { return fechaCancelacion; }
    public void setFechaCancelacion(LocalDateTime fechaCancelacion) { this.fechaCancelacion = fechaCancelacion; }
    public BigDecimal getTotal() { return total; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public EstadoReservacion getEstado() { return estado; }
    public void setEstado(EstadoReservacion estado) { this.estado = estado; }
    public OrigenReservacion getOrigen() { return origen; }
    public void setOrigen(OrigenReservacion origen) { this.origen = origen; }
    public String getNotas() { return notas; }
    public void setNotas(String notas) { this.notas = notas; }
    public LocalDateTime getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDateTime fechaRegistro) { this.fechaRegistro = fechaRegistro; }
}
