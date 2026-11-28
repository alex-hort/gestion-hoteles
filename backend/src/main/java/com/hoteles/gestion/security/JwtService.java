package com.hoteles.gestion.security;

import com.hoteles.gestion.entity.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/**
 * Genera y valida los JWT (HS256). El token lleva: sub = id del usuario, correo, nombre, rol y "ver"
 * (versión de sesión; si no coincide con la de la base de datos el token ya no sirve → cierre de sesión real).
 */
@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    public static final String EMISOR = "hotel-paraiso";
    /** Emisor distinto para el enlace «No fui yo» del correo: nunca sirve como token de sesión (JwtFiltro exige EMISOR). */
    public static final String EMISOR_SEGURIDAD = "hotel-paraiso-seguridad";

    private final SecretKey clave;
    private final long minutos;
    private final long minutosRecordar;
    private final Clock reloj;

    public JwtService(@Value("${app.jwt.secreto:}") String secreto,
                      @Value("${app.jwt.minutos:480}") long minutos,
                      @Value("${app.jwt.minutos-recordar:10080}") long minutosRecordar,
                      Clock reloj) {
        this.clave = Keys.hmacShaKeyFor(bytesDeClave(secreto));
        this.minutos = minutos;
        this.minutosRecordar = minutosRecordar;
        this.reloj = reloj;
    }

    private static byte[] bytesDeClave(String secreto) {
        if (secreto == null || secreto.isBlank()) {
            log.warn("JWT_SECRET no está definido: se generó una clave temporal. Las sesiones se cerrarán al reiniciar el backend.");
            byte[] aleatoria = new byte[64];
            new SecureRandom().nextBytes(aleatoria);
            return aleatoria;
        }
        byte[] b = secreto.getBytes(StandardCharsets.UTF_8);
        if (b.length >= 32) return b;
        try {
            // HS256 exige al menos 256 bits: una clave corta se extiende con SHA-256
            return MessageDigest.getInstance("SHA-256").digest(b);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record TokenEmitido(String token, Instant expira) {
    }

    public TokenEmitido generar(Usuario u, boolean recordarme) {
        Instant ahora = reloj.instant();
        Instant expira = ahora.plus(recordarme ? minutosRecordar : minutos, ChronoUnit.MINUTES);
        String token = Jwts.builder()
                .issuer(EMISOR)
                .subject(String.valueOf(u.getId()))
                .claim("correo", u.getCorreo())
                .claim("nombre", u.getNombreCompleto())
                .claim("rol", u.getRol().name())
                .claim("ver", u.getVersionToken())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(expira))
                .signWith(clave)
                .compact();
        return new TokenEmitido(token, expira);
    }

    /** Lanza ExpiredJwtException si expiró o JwtException si la firma/formato no es válido. */
    public Claims validar(String token) {
        return Jwts.parser().verifyWith(clave).requireIssuer(EMISOR).build().parseSignedClaims(token).getPayload();
    }

    /**
     * Enlace del correo de aviso de inicio de sesión («No fui yo: cerrar todas mis sesiones»). Vale 7 días y solo
     * mientras la versión de sesión no cambie (después de usarlo, o de cerrar sesión, deja de servir).
     */
    public String generarEnlaceSeguridad(Usuario u) {
        Instant ahora = reloj.instant();
        return Jwts.builder()
                .issuer(EMISOR_SEGURIDAD)
                .subject(String.valueOf(u.getId()))
                .claim("uso", "cerrar-sesiones")
                .claim("ver", u.getVersionToken())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plus(7, ChronoUnit.DAYS)))
                .signWith(clave)
                .compact();
    }

    public Claims validarEnlaceSeguridad(String token) {
        return Jwts.parser().verifyWith(clave).requireIssuer(EMISOR_SEGURIDAD).require("uso", "cerrar-sesiones")
                .build().parseSignedClaims(token).getPayload();
    }
}
