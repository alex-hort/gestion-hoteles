package com.hoteles.gestion.entity;

/**
 * Roles del sistema (se comprueban en el SERVIDOR: SecurityConfig + cada servicio).
 * <ul>
 *   <li>HUESPED: se registra, hace su registro de llegada (queda "Pendiente de pago"), reserva y paga en línea y
 *       consulta SOLO su propia información.</li>
 *   <li>RECEPCIONISTA: valida el código de llegada, asigna habitaciones disponibles y listas, cobra en mostrador,
 *       hace check-in / check-out, controla los tiempos de espera y el estado de las habitaciones (limpieza).</li>
 *   <li>GERENTE: reportes, analítica histórica 2020–2026 y segmentación de clientes con Machine Learning (K-Means).
 *       Solo lectura de la operación.</li>
 *   <li>ADMIN: control total: catálogo, usuarios y roles, configuración del sistema y todo lo anterior.</li>
 * </ul>
 */
public enum RolUsuario {
    ADMIN("Administrador"),
    GERENTE("Gerente"),
    RECEPCIONISTA("Recepcionista"),
    HUESPED("Huésped");

    private final String etiqueta;

    RolUsuario(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    /** Personal del hotel (no huésped). */
    public boolean esPersonal() {
        return this != HUESPED;
    }
}
