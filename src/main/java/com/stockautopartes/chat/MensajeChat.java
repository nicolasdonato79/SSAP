package com.stockautopartes.chat;

import com.stockautopartes.solicitud.Solicitud;
import com.stockautopartes.usuario.Usuario;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * Un mensaje del chat de un pedido aceptado: texto, archivo (comprobante) o aviso del sistema.
 * Es un registro del trato: no se edita ni se borra.
 */
@Entity
@Table(name = "mensaje_chat")
public class MensajeChat {

    public enum Tipo { TEXTO, ADJUNTO, SISTEMA }

    /** Qué es un archivo, para poder seguir pagos y envíos. */
    public enum Categoria {
        PAGO("Comprobante de pago"),
        ENVIO("Comprobante de envío"),
        OTRO("Archivo");

        private final String titulo;

        Categoria(String titulo) { this.titulo = titulo; }

        public String getTitulo() { return titulo; }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "solicitud_id")
    private Solicitud solicitud;

    /** null = mensaje del sistema. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_id")
    private Usuario autor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Tipo tipo;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Categoria categoria;

    @Column(length = 2000)
    private String texto;

    @Column(name = "adjunto_nombre", length = 255)
    private String adjuntoNombre;

    @Column(name = "adjunto_tipo", length = 100)
    private String adjuntoTipo;

    @Column(name = "adjunto_bytes")
    private Long adjuntoBytes;

    @Column(name = "adjunto_ruta", length = 300)
    private String adjuntoRuta;

    @Column(name = "adjunto_sha256", length = 64)
    private String adjuntoSha256;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    protected MensajeChat() {
    }

    static MensajeChat texto(Solicitud s, Usuario autor, String texto, Instant ahora) {
        MensajeChat m = new MensajeChat();
        m.solicitud = s;
        m.autor = autor;
        m.tipo = Tipo.TEXTO;
        m.texto = texto;
        m.creadoEn = ahora;
        return m;
    }

    static MensajeChat adjunto(Solicitud s, Usuario autor, Categoria categoria, String nota,
                               String nombre, AlmacenAdjuntos.Guardado archivo, Instant ahora) {
        MensajeChat m = new MensajeChat();
        m.solicitud = s;
        m.autor = autor;
        m.tipo = Tipo.ADJUNTO;
        m.categoria = categoria;
        m.texto = nota;
        m.adjuntoNombre = nombre;
        m.adjuntoTipo = archivo.tipo();
        m.adjuntoBytes = archivo.bytes();
        m.adjuntoRuta = archivo.ruta();
        m.adjuntoSha256 = archivo.sha256();
        m.creadoEn = ahora;
        return m;
    }

    public boolean isSistema() { return tipo == Tipo.SISTEMA; }
    public boolean isAdjunto() { return tipo == Tipo.ADJUNTO; }
    public boolean isImagen() { return adjuntoTipo != null && adjuntoTipo.startsWith("image/"); }

    /** Id del autor sin cargar el usuario (null = sistema). */
    public Long getAutorId() { return autor == null ? null : autor.getId(); }

    /** "230 KB", "1,4 MB". */
    public String getTamanioTexto() {
        if (adjuntoBytes == null) return "";
        if (adjuntoBytes < 1024 * 1024) return Math.max(1, Math.round(adjuntoBytes / 1024.0)) + " KB";
        return String.format(java.util.Locale.ROOT, "%.1f MB", adjuntoBytes / (1024.0 * 1024)).replace('.', ',');
    }

    public Long getId() { return id; }
    public Solicitud getSolicitud() { return solicitud; }
    public Usuario getAutor() { return autor; }
    public Tipo getTipo() { return tipo; }
    public Categoria getCategoria() { return categoria; }
    public String getTexto() { return texto; }
    public String getAdjuntoNombre() { return adjuntoNombre; }
    public String getAdjuntoTipo() { return adjuntoTipo; }
    public Long getAdjuntoBytes() { return adjuntoBytes; }
    public String getAdjuntoRuta() { return adjuntoRuta; }
    public String getAdjuntoSha256() { return adjuntoSha256; }
    public Instant getCreadoEn() { return creadoEn; }
}
