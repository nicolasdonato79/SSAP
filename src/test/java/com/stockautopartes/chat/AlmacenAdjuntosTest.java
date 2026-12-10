package com.stockautopartes.chat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class AlmacenAdjuntosTest {

    @TempDir
    Path carpeta;

    @Test
    void guardaUnPdfConSuHuellaYFueraDelNombreDelUsuario() throws Exception {
        AlmacenAdjuntos almacen = new AlmacenAdjuntos(carpeta.toString());
        byte[] pdf = "%PDF-1.4 comprobante".getBytes(StandardCharsets.US_ASCII);
        AlmacenAdjuntos.Guardado g = almacen.guardar(7, new ByteArrayInputStream(pdf));
        assertEquals("application/pdf", g.tipo());
        assertTrue(g.ruta().startsWith("7/") && g.ruta().endsWith(".pdf"), g.ruta());
        assertEquals(pdf.length, g.bytes());
        assertEquals(64, g.sha256().length());
        assertArrayEquals(pdf, Files.readAllBytes(almacen.resolver(g.ruta())));
    }

    @Test
    void reconoceImagenesPorSuContenido() {
        assertEquals("image/png", AlmacenAdjuntos.tipoPorContenido(
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0}).orElseThrow());
        assertEquals("image/jpeg", AlmacenAdjuntos.tipoPorContenido(
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}).orElseThrow());
        assertEquals("image/webp", AlmacenAdjuntos.tipoPorContenido(
                "RIFF0000WEBPVP8 ".getBytes(StandardCharsets.US_ASCII)).orElseThrow());
    }

    @Test
    void rechazaLoQueNoEsImagenNiPdf() {
        AlmacenAdjuntos almacen = new AlmacenAdjuntos(carpeta.toString());
        byte[] exe = {'M', 'Z', 0, 0};
        ChatException e = assertThrows(ChatException.class, () -> almacen.guardar(1, new ByteArrayInputStream(exe)));
        assertTrue(e.getMessage().contains("PDF"));
    }

    @Test
    void noDejaSalirDeLaCarpeta() {
        AlmacenAdjuntos almacen = new AlmacenAdjuntos(carpeta.toString());
        assertThrows(IllegalArgumentException.class, () -> almacen.resolver("../../etc/passwd"));
    }

    @Test
    void elNombreQuedaLimpioYConLaExtensionReal() {
        assertEquals("comprobante.pdf", ChatService.nombreArchivo("C:\\fakepath\\comprobante.exe", "application/pdf"));
        assertEquals("foto.jpg", ChatService.nombreArchivo("../../foto<1>.png".replace("<1>", ""), "image/jpeg"));
        assertEquals("archivo.png", ChatService.nombreArchivo("", "image/png"));
    }
}
