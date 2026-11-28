package com.hoteles.gestion.service;

import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

/**
 * Fotografías de habitaciones guardadas en disco (carpeta app.uploads.dir/habitaciones).
 * Solo se aceptan JPG, PNG y WEBP de hasta 5 MB; el tipo se comprueba con los primeros bytes del archivo (no solo
 * con la extensión) y el nombre se genera en el servidor, así que no se puede escribir fuera de la carpeta.
 */
@Service
public class ImagenService {

    private static final Logger log = LoggerFactory.getLogger(ImagenService.class);
    public static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Map<String, String> EXTENSIONES = Map.of("jpg", MediaType.IMAGE_JPEG_VALUE,
            "png", MediaType.IMAGE_PNG_VALUE, "webp", "image/webp");

    private final Path carpeta;

    public ImagenService(@Value("${app.uploads.dir:./uploads}") String raiz) {
        this.carpeta = Path.of(raiz).toAbsolutePath().normalize().resolve("habitaciones");
    }

    /** Guarda la imagen y devuelve el nombre del archivo generado. */
    public String guardar(Long idHabitacion, MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new SolicitudInvalidaException("archivo", "Seleccione una imagen.");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new SolicitudInvalidaException("archivo", "La imagen no puede pesar más de 5 MB.");
        }
        String extension;
        try (InputStream in = archivo.getInputStream()) {
            extension = detectarTipo(in.readNBytes(12));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (extension == null) {
            throw new SolicitudInvalidaException("archivo", "Formato no permitido. Use una imagen JPG, PNG o WEBP.");
        }
        String nombre = "hab-" + idHabitacion + "-" + UUID.randomUUID().toString().substring(0, 8) + "." + extension;
        try {
            Files.createDirectories(carpeta);
            try (InputStream in = archivo.getInputStream()) {
                Files.copy(in, carpeta.resolve(nombre));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar la imagen", e);
        }
        return nombre;
    }

    public void eliminar(String nombre) {
        if (nombre == null) return;
        try {
            Files.deleteIfExists(ruta(nombre));
        } catch (IOException | RuntimeException e) {
            log.warn("No se pudo borrar la imagen {}: {}", nombre, e.getMessage());
        }
    }

    public byte[] leer(String nombre) {
        Path p = ruta(nombre);
        if (!Files.exists(p)) {
            throw new RecursoNoEncontradoException("La imagen no existe.");
        }
        try {
            return Files.readAllBytes(p);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String tipoDeContenido(String nombre) {
        String ext = nombre.substring(nombre.lastIndexOf('.') + 1).toLowerCase();
        return EXTENSIONES.getOrDefault(ext, MediaType.APPLICATION_OCTET_STREAM_VALUE);
    }

    private Path ruta(String nombre) {
        Path p = carpeta.resolve(nombre).normalize();
        if (!p.startsWith(carpeta)) {
            throw new RecursoNoEncontradoException("La imagen no existe.");
        }
        return p;
    }

    /** JPG (FF D8 FF), PNG (89 50 4E 47) o WEBP (RIFF....WEBP). */
    static String detectarTipo(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "jpg";
        if (b.length >= 4 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "png";
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "webp";
        return null;
    }
}
