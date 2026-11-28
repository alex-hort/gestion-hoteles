package com.hoteles.gestion;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Se excluye el usuario en memoria de Spring Security: los usuarios viven en la tabla "usuario" y se autentican con JWT.
 * @EnableScheduling: libera cada minuto las retenciones de pago vencidas (ReservacionService.expirarRetenciones).
 * @EnableAsync: los correos (aviso de inicio de sesión y recibo de pago) se envían en segundo plano.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling
@EnableAsync
public class GestionHotelesApplication {

    public static void main(String[] args) {
        SpringApplication.run(GestionHotelesApplication.class, args);
    }
}
