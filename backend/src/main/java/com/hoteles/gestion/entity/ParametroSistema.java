package com.hoteles.gestion.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Parámetro de configuración editable por el administrador (tolerancias de recepción, retención de pago, k del modelo…).
 * Si un parámetro no está en la tabla se usa su valor por defecto (application.properties).
 */
@Entity
@Table(name = "parametro_sistema")
public class ParametroSistema {

    @Id
    @Column(length = 60)
    private String clave;

    @Column(nullable = false, length = 120)
    private String valor;

    @Column(name = "fecha_actualizacion")
    private LocalDateTime fechaActualizacion;

    @Column(name = "actualizado_por", length = 120)
    private String actualizadoPor;

    public String getClave() { return clave; }
    public void setClave(String clave) { this.clave = clave; }
    public String getValor() { return valor; }
    public void setValor(String valor) { this.valor = valor; }
    public LocalDateTime getFechaActualizacion() { return fechaActualizacion; }
    public void setFechaActualizacion(LocalDateTime fechaActualizacion) { this.fechaActualizacion = fechaActualizacion; }
    public String getActualizadoPor() { return actualizadoPor; }
    public void setActualizadoPor(String actualizadoPor) { this.actualizadoPor = actualizadoPor; }
}
