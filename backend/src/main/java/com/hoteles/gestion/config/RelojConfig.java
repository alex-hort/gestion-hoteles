package com.hoteles.gestion.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** Reloj de la aplicación: define qué día es "hoy" para las reservaciones (zona horaria de México por defecto). */
@Configuration
public class RelojConfig {

    @Bean
    public Clock reloj(@Value("${app.zona-horaria:America/Mexico_City}") String zona) {
        return Clock.system(ZoneId.of(zona));
    }
}
