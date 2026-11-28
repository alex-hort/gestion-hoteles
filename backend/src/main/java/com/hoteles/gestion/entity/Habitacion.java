package com.hoteles.gestion.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;

/**
 * Regla clave: el número de habitación puede repetirse en hoteles distintos,
 * pero no dentro del mismo hotel (restricción única id_hotel + numero).
 * Precio, capacidad y descripción se heredan del tipo de habitación; el administrador puede personalizarlos por
 * habitación (si quedan vacíos se usan los del tipo). La fotografía se guarda en disco (ver ImagenService).
 */
@Entity
@Table(name = "habitacion",
        uniqueConstraints = @UniqueConstraint(name = "uk_habitacion_hotel_numero", columnNames = {"id_hotel", "numero"}))
public class Habitacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_habitacion")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_hotel", nullable = false)
    private Hotel hotel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_tipo", nullable = false)
    private TipoHabitacion tipo;

    @Column(nullable = false, length = 10)
    private String numero;

    @Column(nullable = false)
    private Integer piso;

    @Convert(converter = EstadoHabitacionConverter.class)
    @Column(nullable = false, length = 20)
    private EstadoHabitacion estado = EstadoHabitacion.DISPONIBLE;

    /** Tarifa propia por noche; null = la del tipo. */
    @Column(name = "precio_noche", precision = 10, scale = 2)
    private BigDecimal precioNoche;

    /** Capacidad propia; null = la del tipo. */
    @Column(name = "capacidad")
    private Integer capacidad;

    /** Descripción propia; null = la del tipo. */
    @Column(length = 500)
    private String descripcion;

    /** Nombre del archivo de la fotografía (carpeta app.uploads.dir/habitaciones); null = foto genérica. */
    @Column(length = 120)
    private String imagen;

    // ---- valores efectivos (los que se usan para reservar y cobrar)
    public BigDecimal getPrecioEfectivo() { return precioNoche != null ? precioNoche : tipo.getPrecioBase(); }
    public Integer getCapacidadEfectiva() { return capacidad != null ? capacidad : tipo.getCapacidad(); }
    public String getDescripcionEfectiva() { return descripcion != null && !descripcion.isBlank() ? descripcion : tipo.getDescripcion(); }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Hotel getHotel() { return hotel; }
    public void setHotel(Hotel hotel) { this.hotel = hotel; }
    public TipoHabitacion getTipo() { return tipo; }
    public void setTipo(TipoHabitacion tipo) { this.tipo = tipo; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public Integer getPiso() { return piso; }
    public void setPiso(Integer piso) { this.piso = piso; }
    public EstadoHabitacion getEstado() { return estado; }
    public void setEstado(EstadoHabitacion estado) { this.estado = estado; }
    public BigDecimal getPrecioNoche() { return precioNoche; }
    public void setPrecioNoche(BigDecimal precioNoche) { this.precioNoche = precioNoche; }
    public Integer getCapacidad() { return capacidad; }
    public void setCapacidad(Integer capacidad) { this.capacidad = capacidad; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public String getImagen() { return imagen; }
    public void setImagen(String imagen) { this.imagen = imagen; }
}
