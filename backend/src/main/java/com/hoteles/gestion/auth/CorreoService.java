package com.hoteles.gestion.auth;

import com.hoteles.gestion.entity.Usuario;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import com.hoteles.gestion.pagos.dto.Recibo;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Correos por Gmail (SMTP): verificación de la cuenta, aviso de inicio de sesión y recibo de pago.
 * Las credenciales se leen de MAIL_USERNAME / MAIL_PASSWORD. Si no están configuradas (modo desarrollo), el contenido
 * principal se escribe en la consola del backend para poder probar.
 */
@Service
public class CorreoService {

    private static final Logger log = LoggerFactory.getLogger(CorreoService.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String remitente;
    private final String nombreRemitente;
    private final String brevoKey;
    private final String brevoRemitente;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public CorreoService(ObjectProvider<JavaMailSender> mailSender,
                         @Value("${spring.mail.username:}") String remitente,
                         @Value("${app.correo.remitente-nombre:Hotel Paraíso}") String nombreRemitente,
                         @Value("${BREVO_API_KEY:}") String brevoKey,
                         @Value("${BREVO_REMITENTE:}") String brevoRemitente) {
        this.brevoKey = brevoKey;
        this.brevoRemitente = brevoRemitente;
        this.mailSender = mailSender;
        this.remitente = remitente;
        this.nombreRemitente = nombreRemitente;
    }

    public boolean configurado() {
        return brevoConfigurado() || (remitente != null && !remitente.isBlank() && mailSender.getIfAvailable() != null);
    }

    /** @return true si el correo se envió; false si no hay Gmail configurado o falló (el enlace queda en el log). */
    public boolean enviarVerificacion(Usuario u, String enlace, int horasValidez) {
        if (brevoConfigurado()) {
            boolean ok = enviarPorBrevo(u.getCorreo(), "Confirme su cuenta · " + nombreRemitente,
                    textoPlano(u, enlace, horasValidez), html(u, enlace, horasValidez));
            if (!ok) log.warn("Enlace de verificación para {}: {}", u.getCorreo(), enlace);
            return ok;
        }
        if (!configurado()) {
            log.warn("""

                    ================= MODO DESARROLLO (sin MAIL_USERNAME) =================
                    Enlace de verificación para {}:
                    {}
                    ======================================================================""", u.getCorreo(), enlace);
            return false;
        }
        try {
            JavaMailSender sender = mailSender.getObject();
            MimeMessage mensaje = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(mensaje, true, "UTF-8");
            h.setFrom(remitente, nombreRemitente);
            h.setTo(u.getCorreo());
            h.setSubject("Confirme su cuenta · " + nombreRemitente);
            h.setText(textoPlano(u, enlace, horasValidez), html(u, enlace, horasValidez));
            sender.send(mensaje);
            log.info("Correo de verificación enviado a {}", u.getCorreo());
            return true;
        } catch (MessagingException | MailException | UnsupportedEncodingException e) {
            log.error("No se pudo enviar el correo de verificación a {}: {}. Enlace: {}", u.getCorreo(), e.getMessage(), enlace);
            return false;
        }
    }

    private boolean brevoConfigurado() {
        return brevoKey != null && !brevoKey.isBlank() && brevoRemitente != null && !brevoRemitente.isBlank();
    }

    /** Envío por la API HTTP de Brevo (puerto 443): funciona en Render gratis, que bloquea SMTP. */
    private boolean enviarPorBrevo(String para, String asunto, String texto, String html) {
        try {
            String json = "{\"sender\":{\"name\":" + js(nombreRemitente) + ",\"email\":" + js(brevoRemitente.trim()) + "},"
                    + "\"to\":[{\"email\":" + js(para) + "}],"
                    + "\"subject\":" + js(asunto) + ","
                    + "\"htmlContent\":" + js(html) + ","
                    + "\"textContent\":" + js(texto) + "}";
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.brevo.com/v3/smtp/email"))
                    .timeout(Duration.ofSeconds(15))
                    .header("api-key", brevoKey.trim())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() / 100 == 2) {
                log.info("Correo «{}» enviado a {} (Brevo)", asunto, para);
                return true;
            }
            log.error("Brevo rechazó el correo «{}» para {}: HTTP {} {}", asunto, para, resp.statusCode(), resp.body());
            return false;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            log.error("Envío por Brevo interrumpido para {}", para);
            return false;
        } catch (Exception ex) {
            log.error("No se pudo enviar «{}» a {} por Brevo: {}", asunto, para, ex.getMessage());
            return false;
        }
    }

    private static String js(String s) {
        if (s == null) return "\"\"";
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }

    private String textoPlano(Usuario u, String enlace, int horas) {
        return "Estimado(a) " + u.getNombre() + ":\n\n"
                + "Gracias por registrarse en " + nombreRemitente + ". Para activar su cuenta abra el siguiente enlace:\n\n"
                + enlace + "\n\nEl enlace es válido durante " + horas + " horas. Si usted no creó esta cuenta, ignore este mensaje.";
    }

    private String html(Usuario u, String enlace, int horas) {
        String nombre = HtmlUtils.htmlEscape(u.getNombre());
        String hotel = HtmlUtils.htmlEscape(nombreRemitente);
        String url = HtmlUtils.htmlEscape(enlace);
        return """
                <!doctype html>
                <html lang="es"><body style="margin:0;padding:0;background:#f4f1ec;font-family:Georgia,'Times New Roman',serif;color:#14181f">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#f4f1ec;padding:40px 0">
                 <tr><td align="center">
                  <table role="presentation" width="560" cellpadding="0" cellspacing="0" style="background:#ffffff;max-width:560px">
                   <tr><td style="background:#14181f;border-top:5px solid #5a4624;padding:28px 40px;text-align:center">
                     <div style="color:#ffffff;font-family:Helvetica,Arial,sans-serif;font-size:13px;letter-spacing:6px;text-transform:uppercase">%s</div>
                   </td></tr>
                   <tr><td style="padding:48px 48px 16px 48px;text-align:center">
                     <div style="font-size:30px;font-weight:normal">Confirme su correo</div>
                     <div style="width:42px;border-top:1px solid #14181f;margin:22px auto"></div>
                     <p style="font-size:16px;line-height:1.7;color:#4a4a4a;margin:0">Estimado(a) %s, gracias por crear su cuenta.
                     Para comenzar a reservar y administrar sus estancias, confirme su dirección de correo electrónico.</p>
                   </td></tr>
                   <tr><td align="center" style="padding:24px 48px 8px 48px">
                     <a href="%s" style="display:inline-block;background:#000000;color:#ffffff;text-decoration:none;font-family:Helvetica,Arial,sans-serif;font-size:11px;font-weight:bold;letter-spacing:3px;text-transform:uppercase;padding:18px 40px">Confirmar mi cuenta</a>
                   </td></tr>
                   <tr><td style="padding:24px 48px 40px 48px;text-align:center;font-family:Helvetica,Arial,sans-serif;font-size:12px;line-height:1.7;color:#8a8a8a">
                     El enlace es válido durante %d horas. Si el botón no funciona, copie esta dirección en su navegador:<br>
                     <a href="%s" style="color:#5a4624;word-break:break-all">%s</a><br><br>
                     Si usted no creó esta cuenta, puede ignorar este mensaje.
                   </td></tr>
                   <tr><td style="background:#0b0d11;padding:18px;text-align:center;color:#bfb8aa;font-family:Helvetica,Arial,sans-serif;font-size:10px;letter-spacing:3px;text-transform:uppercase">%s · Sistema de reservaciones</td></tr>
                  </table>
                 </td></tr>
                </table>
                </body></html>
                """.formatted(hotel, nombre, url, horas, url, url, hotel);
    }

    // ================================================================== correo genérico

    private static final Locale MX = Locale.forLanguageTag("es-MX");
    private static final DateTimeFormatter FECHA_LARGA = DateTimeFormatter.ofPattern("EEE, d 'de' MMM 'de' yyyy", MX);
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy, HH:mm 'h'", MX);

    /** @return true si se envió; false si no hay Gmail configurado o falló (se deja constancia en la consola). */
    private boolean enviar(String para, String asunto, String texto, String html, String resumenConsola) {
        if (brevoConfigurado()) {
            return enviarPorBrevo(para, asunto, texto, html);
        }
        if (!configurado()) {
            log.warn("""

                    ================= MODO DESARROLLO (sin MAIL_USERNAME) =================
                    Correo para {} — {}
                    {}
                    ======================================================================""", para, asunto, resumenConsola);
            return false;
        }
        try {
            JavaMailSender sender = mailSender.getObject();
            MimeMessage mensaje = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(mensaje, true, "UTF-8");
            h.setFrom(remitente, nombreRemitente);
            h.setTo(para);
            h.setSubject(asunto);
            h.setText(texto, html);
            sender.send(mensaje);
            log.info("Correo «{}» enviado a {}", asunto, para);
            return true;
        } catch (MessagingException | MailException | UnsupportedEncodingException e) {
            log.error("No se pudo enviar «{}» a {}: {}", asunto, para, e.getMessage());
            return false;
        }
    }

    private static String e(Object o) {
        return o == null ? "" : HtmlUtils.htmlEscape(String.valueOf(o));
    }

    private static String dinero(BigDecimal v) {
        return v == null ? "—" : NumberFormat.getCurrencyInstance(MX).format(v);
    }

    private static String fecha(LocalDate f) {
        return f == null ? "—" : FECHA_LARGA.format(f);
    }

    /** Marco común (misma línea visual del sitio: barra noche con filete dorado). */
    private String marco(String contenido) {
        String hotel = e(nombreRemitente);
        return """
                <!doctype html>
                <html lang="es"><body style="margin:0;padding:0;background:#f4f1ec;font-family:'Helvetica Neue',Helvetica,Arial,sans-serif;color:#14181f">
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#f4f1ec;padding:32px 0">
                 <tr><td align="center">
                  <table role="presentation" width="600" cellpadding="0" cellspacing="0" style="background:#ffffff;max-width:600px;width:100%%">
                   <tr><td style="background:#14181f;border-top:5px solid #5a4624;padding:26px 40px;text-align:center">
                     <div style="color:#ffffff;font-size:13px;letter-spacing:6px;text-transform:uppercase;font-weight:300">%s</div>
                   </td></tr>
                   %s
                   <tr><td style="background:#0b0d11;padding:18px;text-align:center;color:#bfb8aa;font-size:10px;letter-spacing:3px;text-transform:uppercase">%s · Sistema de reservaciones</td></tr>
                  </table>
                 </td></tr>
                </table>
                </body></html>
                """.formatted(hotel, contenido, hotel);
    }

    // ================================================================== aviso de inicio de sesión

    /**
     * Aviso de que se inició sesión en la cuenta (fecha, hora, navegador e IP) con el botón «No fui yo», que cierra
     * todas las sesiones de inmediato.
     */
    public boolean enviarAvisoInicioSesion(Usuario u, LocalDateTime fecha, String ip, String navegador, String enlaceNoFuiYo) {
        String cuando = FECHA_HORA.format(fecha);
        String quien = navegador == null ? "Navegador desconocido" : navegador;
        String desde = ip == null ? "—" : ip;
        String texto = "Estimado(a) " + u.getNombre() + ":\n\nSe inició sesión en su cuenta de " + nombreRemitente + ".\n\n"
                + "Fecha: " + cuando + "\nDispositivo: " + quien + "\nDirección IP: " + desde + "\nCuenta: " + u.getCorreo()
                + " (" + u.getRol().getEtiqueta() + ")\n\nSi fue usted, no necesita hacer nada.\n"
                + "Si NO fue usted, cierre todas las sesiones desde este enlace y cambie su contraseña:\n" + enlaceNoFuiYo;
        String contenido = """
                <tr><td style="padding:44px 48px 10px 48px;text-align:center">
                  <div style="font-family:Georgia,'Times New Roman',serif;font-size:28px">Nuevo inicio de sesión</div>
                  <div style="width:42px;border-top:1px solid #14181f;margin:20px auto"></div>
                  <p style="font-size:15px;line-height:1.7;color:#4a4a4a;margin:0">Estimado(a) %s, se acaba de iniciar sesión en su cuenta.
                  Le avisamos para que pueda comprobar que la solicitud fue suya.</p>
                </td></tr>
                <tr><td style="padding:18px 48px">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="background:#f7f5f1;font-size:14px">
                    <tr><td style="padding:12px 16px;color:#6b665c;width:130px">Fecha y hora</td><td style="padding:12px 16px;font-weight:bold">%s</td></tr>
                    <tr><td style="padding:12px 16px;color:#6b665c;border-top:1px solid #e8e3da">Dispositivo</td><td style="padding:12px 16px;border-top:1px solid #e8e3da">%s</td></tr>
                    <tr><td style="padding:12px 16px;color:#6b665c;border-top:1px solid #e8e3da">Dirección IP</td><td style="padding:12px 16px;border-top:1px solid #e8e3da">%s</td></tr>
                    <tr><td style="padding:12px 16px;color:#6b665c;border-top:1px solid #e8e3da">Cuenta</td><td style="padding:12px 16px;border-top:1px solid #e8e3da">%s · %s</td></tr>
                  </table>
                </td></tr>
                <tr><td style="padding:10px 48px 6px 48px;text-align:center;font-size:14px;color:#4a4a4a;line-height:1.7">
                  <strong>¿Fue usted?</strong> No necesita hacer nada.<br>¿No reconoce este acceso? Cierre todas las sesiones ahora:
                </td></tr>
                <tr><td align="center" style="padding:14px 48px 10px 48px">
                  <a href="%s" style="display:inline-block;background:#a12a1c;color:#ffffff;text-decoration:none;font-size:11px;font-weight:bold;letter-spacing:3px;text-transform:uppercase;padding:17px 36px">No fui yo · cerrar sesiones</a>
                </td></tr>
                <tr><td style="padding:16px 48px 36px 48px;text-align:center;font-size:12px;line-height:1.7;color:#8a8a8a">
                  El enlace es válido durante 7 días. Después de usarlo, cambie su contraseña.<br>Nunca le pediremos su contraseña por correo.
                </td></tr>
                """.formatted(e(u.getNombre()), e(cuando), e(quien), e(desde), e(u.getCorreo()), e(u.getRol().getEtiqueta()), e(enlaceNoFuiYo));
        return enviar(u.getCorreo(), "Nuevo inicio de sesión en su cuenta · " + nombreRemitente, texto, marco(contenido),
                "Inicio de sesión el " + cuando + " desde " + quien + " (" + desde + "). «No fui yo»: " + enlaceNoFuiYo);
    }

    // ================================================================== recibo de pago

    /** El mismo recibo digital de la pantalla /reservaciones/{id}/recibo, enviado al correo del huésped. */
    public boolean enviarRecibo(Recibo r, String enlaceRecibo) {
        String noches = r.noches() + (r.noches() == 1 ? " noche" : " noches");
        String texto = "Recibo " + r.numeroRecibo() + " · " + nombreRemitente + "\n\n"
                + "¡Pago aprobado! Su reservación está confirmada.\n"
                + "Código de confirmación: " + r.codigoConfirmacion() + "\nFolio: " + r.folio() + "\n\n"
                + "Huésped: " + r.huesped() + "\nHotel: " + r.hotel() + " · " + r.direccionHotel() + ", " + r.ciudad() + "\n"
                + "Habitación: " + r.habitacion() + " · " + r.tipo() + " · " + r.huespedes() + " huésped(es)\n"
                + "Entrada: " + fecha(r.entrada()) + " (a partir de las 15:00)\nSalida: " + fecha(r.salida()) + " (antes de las 12:00)\n\n"
                + "Hospedaje: " + noches + " × " + dinero(r.precioNoche()) + " = " + dinero(r.subtotal()) + "\n"
                + "Impuestos (IVA " + r.tasaIva() + " % + ISH " + r.tasaIsh() + " %): " + dinero(r.impuestos()) + "\n"
                + "TOTAL PAGADO (" + r.moneda() + "): " + dinero(r.total()) + "\n\n"
                + "Método: " + (r.metodoPago() == null ? "Tarjeta" : r.metodoPago()) + " · " + r.proveedor() + "\nReferencia: " + r.referencia()
                + (r.modoPrueba() ? "\n\nTransacción de PRUEBA (Stripe en modo de prueba): no se realizó ningún cargo real." : "")
                + "\n\nVer recibo en línea: " + enlaceRecibo;
        String fila = "<tr><td style=\"padding:8px 0;color:#14181f;font-weight:bold;width:120px;vertical-align:top\">%s</td><td style=\"padding:8px 0;color:#4a4a4a\">%s</td></tr>";
        String contenido = """
                <tr><td style="padding:0">
                  <div style="background:#319055;color:#ffffff;padding:16px 40px;font-size:15px"><strong style="color:#ffffff">✓ ¡Pago aprobado! Su reservación está confirmada.</strong><br>
                  <span style="font-size:13px;color:#e9f6ee">Guarde su código de confirmación; también lo verá en «Mis reservaciones».</span></div>
                </td></tr>
                <tr><td style="padding:30px 40px 0 40px">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="border-bottom:1px solid #eeeeee">
                    <tr>
                      <td style="padding-bottom:18px;vertical-align:top"><div style="font-size:18px;font-weight:bold;color:#14181f">%s</div>
                        <div style="font-size:13px;color:#888888">%s, %s</div></td>
                      <td style="padding-bottom:18px;text-align:right;vertical-align:top">
                        <div style="font-size:11px;letter-spacing:3px;text-transform:uppercase;color:#888888">Recibo</div>
                        <div style="font-family:'Courier New',monospace;font-size:16px;font-weight:bold;color:#007F86">%s</div>
                        <div style="font-size:12px;color:#888888">%s</div></td>
                    </tr>
                  </table>
                </td></tr>
                <tr><td style="padding:24px 40px">
                  <div style="border:1px dashed #007F86;background:#f3fafa;border-radius:8px;padding:18px;text-align:center">
                    <div style="font-size:11px;letter-spacing:3px;text-transform:uppercase;color:#00666b;font-weight:bold">Código de confirmación</div>
                    <div style="font-size:30px;letter-spacing:4px;color:#007F86;font-weight:800;margin:6px 0">%s</div>
                    <div style="font-size:13px;color:#666666">Folio de la reservación %s · %s</div>
                  </div>
                </td></tr>
                <tr><td style="padding:0 40px">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="font-size:15px">%s%s%s%s</table>
                </td></tr>
                <tr><td style="padding:18px 40px 0 40px">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="font-size:15px;color:#4a4a4a">
                    <tr><td style="padding:10px 0;border-bottom:1px solid #eeeeee">Hospedaje: %s × %s</td><td style="padding:10px 0;border-bottom:1px solid #eeeeee;text-align:right">%s</td></tr>
                    <tr><td style="padding:10px 0;border-bottom:2px solid #14181f">Impuestos (IVA %s %% + ISH %s %%)</td><td style="padding:10px 0;border-bottom:2px solid #14181f;text-align:right">%s</td></tr>
                    <tr><td style="padding:12px 0;font-size:18px;font-weight:800;color:#14181f">Total pagado (%s)</td><td style="padding:12px 0;text-align:right;font-size:18px;font-weight:800;color:#14181f">%s</td></tr>
                  </table>
                </td></tr>
                <tr><td style="padding:10px 40px 0 40px">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" style="font-size:15px">%s%s%s</table>
                </td></tr>
                <tr><td style="padding:14px 40px 8px 40px;text-align:center;font-size:12.5px;color:#c4501f">%s</td></tr>
                <tr><td align="center" style="padding:14px 40px 36px 40px">
                  <a href="%s" style="display:inline-block;background:#007F86;color:#ffffff;text-decoration:none;font-size:13px;font-weight:bold;padding:13px 30px;border-radius:4px">Ver recibo en línea</a>
                </td></tr>
                """.formatted(
                e(r.hotel()), e(r.direccionHotel()), e(r.ciudad()), e(r.numeroRecibo()),
                e(r.fechaPago() == null ? "" : FECHA_HORA.format(r.fechaPago())),
                e(r.codigoConfirmacion()), e(r.folio()), e(r.estadoReservacion()),
                fila.formatted("Huésped", e(r.huesped()) + "<br><span style=\"font-size:12px;color:#888888\">" + e(r.correo()) + "</span>"),
                fila.formatted("Habitación", e(r.habitacion() + " · " + r.tipo() + " · " + r.huespedes() + (r.huespedes() == 1 ? " huésped" : " huéspedes"))),
                fila.formatted("Entrada", e(fecha(r.entrada()) + " (a partir de las 15:00)")),
                fila.formatted("Salida", e(fecha(r.salida()) + " (antes de las 12:00)")),
                e(noches), e(dinero(r.precioNoche())), e(dinero(r.subtotal())),
                e(r.tasaIva().stripTrailingZeros().toPlainString()), e(r.tasaIsh().stripTrailingZeros().toPlainString()), e(dinero(r.impuestos())),
                e(r.moneda()), e(dinero(r.total())),
                fila.formatted("Método", e((r.metodoPago() == null ? "Tarjeta" : r.metodoPago()) + " · " + r.proveedor())),
                fila.formatted("Estado del pago", "<span style=\"display:inline-block;border:1px solid #319055;color:#26743f;background:#eef8f1;border-radius:12px;padding:2px 10px;font-size:12px;font-weight:bold\">✓ " + e(r.estadoPago()) + "</span>"),
                fila.formatted("Referencia", "<code style=\"font-size:12.5px;color:#555555\">" + e(r.referencia()) + "</code>"),
                r.modoPrueba() ? "Transacción de PRUEBA (Stripe en modo de prueba): no se realizó ningún cargo real." : "",
                e(enlaceRecibo));
        return enviar(r.correo(), "Recibo " + r.numeroRecibo() + " · Reservación confirmada " + r.codigoConfirmacion(), texto,
                marco(contenido), "Recibo " + r.numeroRecibo() + " · código " + r.codigoConfirmacion() + " · total " + dinero(r.total()));
    }
}
