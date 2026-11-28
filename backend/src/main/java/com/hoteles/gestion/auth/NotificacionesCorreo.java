package com.hoteles.gestion.auth;

import com.hoteles.gestion.pagos.PagoService;
import com.hoteles.gestion.pagos.dto.Recibo;
import com.hoteles.gestion.repository.UsuarioRepository;
import com.hoteles.gestion.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Correos automáticos, en segundo plano y DESPUÉS de confirmar la transacción (si el correo falla, el inicio de sesión
 * o el pago no se ven afectados):
 * <ul>
 *   <li>Aviso de inicio de sesión, con el botón «No fui yo» que cierra todas las sesiones.</li>
 *   <li>Recibo digital del pago, igual al de la pantalla, cuando Stripe aprueba el cobro.</li>
 * </ul>
 */
@Component
public class NotificacionesCorreo {

    private static final Logger log = LoggerFactory.getLogger(NotificacionesCorreo.class);

    private final CorreoService correo;
    private final UsuarioRepository usuarios;
    private final JwtService jwt;
    private final PagoService pagos;
    private final String frontendUrl;
    private final boolean avisoInicioSesion;
    private final boolean enviarRecibo;

    public NotificacionesCorreo(CorreoService correo, UsuarioRepository usuarios, JwtService jwt, PagoService pagos,
                                @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl,
                                @Value("${app.correo.aviso-inicio-sesion:true}") boolean avisoInicioSesion,
                                @Value("${app.correo.enviar-recibo:true}") boolean enviarRecibo) {
        this.correo = correo;
        this.usuarios = usuarios;
        this.jwt = jwt;
        this.pagos = pagos;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        this.avisoInicioSesion = avisoInicioSesion;
        this.enviarRecibo = enviarRecibo;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alIniciarSesion(AuthService.InicioSesion evento) {
        if (!avisoInicioSesion) return;
        try {
            usuarios.findById(evento.idUsuario()).ifPresent(u -> correo.enviarAvisoInicioSesion(u, evento.fecha(), evento.ip(),
                    evento.navegador(), frontendUrl + "/seguridad/cerrar-sesiones?token=" + jwt.generarEnlaceSeguridad(u)));
        } catch (RuntimeException e) {
            log.error("No se pudo preparar el aviso de inicio de sesión: {}", e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alAprobarPago(PagoService.PagoAprobado evento) {
        if (!enviarRecibo) return;
        try {
            Recibo r = pagos.reciboDePago(evento.idPago());
            correo.enviarRecibo(r, frontendUrl + "/reservaciones/" + evento.idReservacion() + "/recibo");
        } catch (RuntimeException e) {
            log.error("No se pudo enviar el recibo del pago {}: {}", evento.idPago(), e.getMessage());
        }
    }
}
