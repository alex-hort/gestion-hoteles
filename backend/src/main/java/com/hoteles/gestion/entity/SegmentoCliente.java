package com.hoteles.gestion.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Último segmento asignado a cada cliente por el modelo K-Means (se reescribe cada vez que el gerente entrena el modelo).
 * Lo usa recepción para reconocer al cliente (por ejemplo, «Frecuente leal») al validar su código de llegada.
 */
@Entity
@Table(name = "segmento_cliente",
        uniqueConstraints = @UniqueConstraint(name = "uk_segmento_correo", columnNames = "correo"))
public class SegmentoCliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_segmento_cliente")
    private Long id;

    @Column(nullable = false, length = 120)
    private String correo;

    @Column(nullable = false, length = 120)
    private String nombre;

    /** Número de grupo del modelo (0..k-1). */
    @Column(nullable = false)
    private Integer grupo;

    /** Nombre de negocio del grupo (Corporativos, Frecuentes leales, Alta gama, Familias vacacionales, Ocasionales…). */
    @Column(nullable = false, length = 60)
    private String segmento;

    @Column(nullable = false)
    private Integer estancias;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal gasto;

    @Column(name = "fecha_calculo", nullable = false)
    private LocalDateTime fechaCalculo;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public Integer getGrupo() { return grupo; }
    public void setGrupo(Integer grupo) { this.grupo = grupo; }
    public String getSegmento() { return segmento; }
    public void setSegmento(String segmento) { this.segmento = segmento; }
    public Integer getEstancias() { return estancias; }
    public void setEstancias(Integer estancias) { this.estancias = estancias; }
    public BigDecimal getGasto() { return gasto; }
    public void setGasto(BigDecimal gasto) { this.gasto = gasto; }
    public LocalDateTime getFechaCalculo() { return fechaCalculo; }
    public void setFechaCalculo(LocalDateTime fechaCalculo) { this.fechaCalculo = fechaCalculo; }
}
