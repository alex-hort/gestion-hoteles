package com.hoteles.gestion.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Intento de cobro de una reservación. Con Stripe, {@code referencia} es el id del PaymentIntent (pi_...);
 * en la simulación local es "sim_...". Nunca se guardan números de tarjeta: solo la marca y los últimos 4 dígitos.
 */
@Entity
@Table(name = "pago",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_pago_referencia", columnNames = "referencia"),
                @UniqueConstraint(name = "uk_pago_recibo", columnNames = "numero_recibo")
        },
        indexes = @Index(name = "ix_pago_reservacion", columnList = "id_reservacion"))
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_pago")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_reservacion", nullable = false)
    private Reservacion reservacion;

    /** "Stripe" o "Simulación". */
    @Column(nullable = false, length = 20)
    private String proveedor;

    @Column(nullable = false, length = 80)
    private String referencia;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal monto;

    @Column(nullable = false, length = 3)
    private String moneda = "MXN";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoPago estado = EstadoPago.PENDIENTE;

    @Column(name = "marca_tarjeta", length = 20)
    private String marcaTarjeta;

    @Column(length = 4)
    private String ultimos4;

    /** Motivo del rechazo devuelto por Stripe (en español cuando se conoce el código). */
    @Column(length = 300)
    private String mensaje;

    @Column(name = "numero_recibo", length = 30)
    private String numeroRecibo;

    @Column(name = "id_reembolso", length = 80)
    private String idReembolso;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_actualizacion")
    private LocalDateTime fechaActualizacion;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Reservacion getReservacion() { return reservacion; }
    public void setReservacion(Reservacion reservacion) { this.reservacion = reservacion; }
    public String getProveedor() { return proveedor; }
    public void setProveedor(String proveedor) { this.proveedor = proveedor; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public String getMoneda() { return moneda; }
    public void setMoneda(String moneda) { this.moneda = moneda; }
    public EstadoPago getEstado() { return estado; }
    public void setEstado(EstadoPago estado) { this.estado = estado; }
    public String getMarcaTarjeta() { return marcaTarjeta; }
    public void setMarcaTarjeta(String marcaTarjeta) { this.marcaTarjeta = marcaTarjeta; }
    public String getUltimos4() { return ultimos4; }
    public void setUltimos4(String ultimos4) { this.ultimos4 = ultimos4; }
    public String getMensaje() { return mensaje; }
    public void setMensaje(String mensaje) { this.mensaje = mensaje; }
    public String getNumeroRecibo() { return numeroRecibo; }
    public void setNumeroRecibo(String numeroRecibo) { this.numeroRecibo = numeroRecibo; }
    public String getIdReembolso() { return idReembolso; }
    public void setIdReembolso(String idReembolso) { this.idReembolso = idReembolso; }
    public LocalDateTime getFechaCreacion() { return fechaCreacion; }
    public void setFechaCreacion(LocalDateTime fechaCreacion) { this.fechaCreacion = fechaCreacion; }
    public LocalDateTime getFechaActualizacion() { return fechaActualizacion; }
    public void setFechaActualizacion(LocalDateTime fechaActualizacion) { this.fechaActualizacion = fechaActualizacion; }

    /** "Visa •••• 4242" o null si aún no se conoce la tarjeta. */
    public String descripcionTarjeta() {
        if (ultimos4 == null) return null;
        String marca = marcaTarjeta == null ? "Tarjeta" : Character.toUpperCase(marcaTarjeta.charAt(0)) + marcaTarjeta.substring(1);
        return marca + " •••• " + ultimos4;
    }
}
