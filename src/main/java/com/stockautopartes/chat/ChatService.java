package com.stockautopartes.chat;

import com.stockautopartes.solicitud.Solicitud;
import com.stockautopartes.solicitud.SolicitudRepository;
import com.stockautopartes.usuario.Usuario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * Chat de un pedido aceptado (issue #10). Solo lo usan su comprador y su vendedor.
 * Lo que se dice y los comprobantes quedan como registro del trato: no se editan ni se borran.
 */
@Service
public class ChatService {

    public static final int MAX_TEXTO = 2000;
    private static final int MAX_NOMBRE_ARCHIVO = 255;

    private final MensajeChatRepository mensajes;
    private final SolicitudRepository solicitudes;
    private final AlmacenAdjuntos almacen;
    private final Clock clock;

    public ChatService(MensajeChatRepository mensajes, SolicitudRepository solicitudes, AlmacenAdjuntos almacen,
                       Clock clock) {
        this.mensajes = mensajes;
        this.solicitudes = solicitudes;
        this.almacen = almacen;
        this.clock = clock;
    }

    /** El pedido, solo si este usuario es parte (si no, 404: no se revela que existe). */
    @Transactional(readOnly = true)
    public Solicitud pedido(Usuario yo, UUID uuid) {
        return solicitudes.findByUuid(uuid)
                .filter(s -> s.getComprador().getId().equals(yo.getId()) || s.getVendedor().getId().equals(yo.getId()))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    /** Mensajes posteriores a {@code despuesDe} (0 = todos), y los marca como leídos por este usuario. */
    @Transactional
    public List<MensajeChat> leer(Usuario yo, Solicitud s, long despuesDe) {
        List<MensajeChat> lista = mensajes.findBySolicitud_IdAndIdGreaterThanOrderByIdAsc(s.getId(), despuesDe);
        if (!lista.isEmpty()) mensajes.marcarLeido(s.getId(), yo.getId(), lista.get(lista.size() - 1).getId());
        return lista;
    }

    @Transactional
    public MensajeChat enviarTexto(Usuario yo, Solicitud s, String texto) {
        exigirAbierto(s);
        String t = texto == null ? "" : texto.strip();
        if (t.isEmpty()) throw new ChatException("Escribí un mensaje.");
        if (t.length() > MAX_TEXTO) throw new ChatException("El mensaje puede tener hasta " + MAX_TEXTO + " caracteres.");
        return mensajes.save(MensajeChat.texto(s, yo, t, clock.instant()));
    }

    @Transactional
    public MensajeChat adjuntar(Usuario yo, Solicitud s, MultipartFile archivo, String categoria, String nota) {
        exigirAbierto(s);
        if (archivo == null || archivo.isEmpty()) throw new ChatException("Elegí un archivo.");
        if (archivo.getSize() > AlmacenAdjuntos.MAXIMO_BYTES) throw new ChatException("El archivo puede pesar hasta 10 MB.");
        MensajeChat.Categoria cat;
        try {
            cat = MensajeChat.Categoria.valueOf(categoria == null ? "" : categoria);
        } catch (IllegalArgumentException e) {
            throw new ChatException("Elegí qué es el archivo: comprobante de pago, de envío u otro.");
        }
        String n = nota == null ? "" : nota.strip();
        if (n.length() > MAX_TEXTO) throw new ChatException("La nota puede tener hasta " + MAX_TEXTO + " caracteres.");
        AlmacenAdjuntos.Guardado guardado;
        try (InputStream in = archivo.getInputStream()) {
            guardado = almacen.guardar(s.getId(), in);
        } catch (IOException e) {
            throw new ChatException("No se pudo guardar el archivo. Probá de nuevo.");
        }
        return mensajes.save(MensajeChat.adjunto(s, yo, cat, n.isEmpty() ? null : n,
                nombreArchivo(archivo.getOriginalFilename(), guardado.tipo()), guardado, clock.instant()));
    }

    /** Un archivo del chat, solo para quien es parte del pedido. */
    @Transactional(readOnly = true)
    public MensajeChat adjunto(Usuario yo, UUID uuid, long mensajeId) {
        Solicitud s = pedido(yo, uuid);
        return mensajes.findById(mensajeId)
                .filter(m -> m.isAdjunto() && m.getSolicitud().getId().equals(s.getId()))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    public java.nio.file.Path archivo(MensajeChat m) {
        return almacen.resolver(m.getAdjuntoRuta());
    }

    /** Mensajes sin leer de este usuario, por id de pedido. */
    @Transactional(readOnly = true)
    public Map<Long, Long> sinLeerPorPedido(Usuario yo) {
        Map<Long, Long> m = new HashMap<>();
        for (Object[] fila : mensajes.sinLeerPorPedido(yo.getId())) {
            m.put(((Number) fila[0]).longValue(), ((Number) fila[1]).longValue());
        }
        return m;
    }

    @Transactional(readOnly = true)
    public long sinLeer(Usuario yo) {
        return sinLeerPorPedido(yo).values().stream().mapToLong(Long::longValue).sum();
    }

    private static void exigirAbierto(Solicitud s) {
        if (!s.isAceptada()) throw new ChatException("El chat se abre cuando el pedido queda aceptado.");
    }

    /** Nombre para mostrar: sin carpetas ni caracteres raros, y con la extensión del tipo real. */
    static String nombreArchivo(String original, String tipo) {
        String n = original == null ? "" : original.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"<>|*?:]", "").strip();
        String ext = switch (tipo) {
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            case "image/webp" -> ".webp";
            default -> ".pdf";
        };
        if (n.isEmpty()) n = "archivo" + ext;
        int punto = n.lastIndexOf('.');
        String base = punto > 0 ? n.substring(0, punto) : n;
        if (base.length() > MAX_NOMBRE_ARCHIVO - ext.length()) base = base.substring(0, MAX_NOMBRE_ARCHIVO - ext.length());
        return base + ext;
    }
}
