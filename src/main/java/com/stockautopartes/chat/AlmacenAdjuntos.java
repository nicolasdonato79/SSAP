package com.stockautopartes.chat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Guarda los archivos del chat en disco, en {carpeta}/{id del pedido}/{uuid}.{ext}.
 * El nombre que puso el usuario nunca se usa como ruta. El tipo se decide por el contenido
 * (no por la extensión ni por lo que diga el navegador): solo JPG, PNG, WEBP y PDF.
 */
@Component
public class AlmacenAdjuntos {

    public static final long MAXIMO_BYTES = 10L * 1024 * 1024;

    /** Lo que quedó guardado: ruta relativa a la carpeta, tipo real, tamaño y huella. */
    public record Guardado(String ruta, String tipo, long bytes, String sha256) {
    }

    private final Path raiz;

    public AlmacenAdjuntos(@Value("${app.chat.carpeta-adjuntos}") String carpeta) {
        this.raiz = Path.of(carpeta).toAbsolutePath().normalize();
    }

    public Guardado guardar(long solicitudId, InputStream entrada) throws IOException {
        byte[] datos = entrada.readNBytes((int) MAXIMO_BYTES + 1);
        if (datos.length == 0) throw new ChatException("El archivo está vacío.");
        if (datos.length > MAXIMO_BYTES) throw new ChatException("El archivo puede pesar hasta 10 MB.");
        String tipo = tipoPorContenido(datos).orElseThrow(() ->
                new ChatException("Solo se pueden mandar imágenes (JPG, PNG, WEBP) o PDF."));
        String ruta = solicitudId + "/" + UUID.randomUUID() + extension(tipo);
        Path destino = resolver(ruta);
        Files.createDirectories(destino.getParent());
        Files.write(destino, datos);
        return new Guardado(ruta, tipo, datos.length, sha256(datos));
    }

    /** La ruta absoluta de un archivo guardado (nunca fuera de la carpeta). */
    public Path resolver(String ruta) {
        Path p = raiz.resolve(ruta).normalize();
        if (!p.startsWith(raiz)) throw new IllegalArgumentException("Ruta fuera de la carpeta de adjuntos");
        return p;
    }

    /** Tipo real según los primeros bytes. */
    static Optional<String> tipoPorContenido(byte[] b) {
        if (empieza(b, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) return Optional.of("image/png");
        if (empieza(b, 0, 0xFF, 0xD8, 0xFF)) return Optional.of("image/jpeg");
        if (empieza(b, 0, 'R', 'I', 'F', 'F') && empieza(b, 8, 'W', 'E', 'B', 'P')) return Optional.of("image/webp");
        if (empieza(b, 0, '%', 'P', 'D', 'F', '-')) return Optional.of("application/pdf");
        return Optional.empty();
    }

    private static boolean empieza(byte[] b, int desde, int... firma) {
        if (b.length < desde + firma.length) return false;
        for (int i = 0; i < firma.length; i++) {
            if ((b[desde + i] & 0xFF) != firma[i]) return false;
        }
        return true;
    }

    private static String extension(String tipo) {
        return switch (tipo) {
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            case "image/webp" -> ".webp";
            default -> ".pdf";
        };
    }

    static String sha256(byte[] datos) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
