package com.stockautopartes.chat;

import com.stockautopartes.solicitud.Solicitud;
import com.stockautopartes.usuario.Usuario;
import com.stockautopartes.usuario.UsuarioActual;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Chat de un pedido aceptado. La página trae todos los mensajes; después, con HTMX, se piden solo los
 * nuevos cada 5 segundos (o al mandar algo) y se agregan al final.
 */
@Controller
@RequestMapping("/chat/{uuid}")
public class ChatController {

    private final ChatService chat;
    private final UsuarioActual usuarioActual;

    public ChatController(ChatService chat, UsuarioActual usuarioActual) {
        this.chat = chat;
        this.usuarioActual = usuarioActual;
    }

    @GetMapping
    public String ver(@PathVariable UUID uuid, Model model) {
        Usuario yo = usuarioActual.obtener();
        Solicitud s = chat.pedido(yo, uuid);
        if (!s.isAceptada()) return "redirect:/pedidos";
        List<MensajeChat> lista = chat.leer(yo, s, 0);
        model.addAttribute("s", s);
        model.addAttribute("soyVendedor", s.getVendedor().getId().equals(yo.getId()));
        model.addAttribute("mensajes", lista);
        model.addAttribute("ultimoId", lista.isEmpty() ? 0 : lista.get(lista.size() - 1).getId());
        model.addAttribute("categorias", MensajeChat.Categoria.values());
        model.addAttribute("maxTexto", ChatService.MAX_TEXTO);
        return "chat";
    }

    /** Lo nuevo desde {@code despuesDe}: lo pide la página cada 5 segundos. */
    @GetMapping("/mensajes")
    public String nuevos(@PathVariable UUID uuid, @RequestParam(defaultValue = "0") long despuesDe, Model model) {
        Usuario yo = usuarioActual.obtener();
        return nuevos(yo, chat.pedido(yo, uuid), despuesDe, null, model);
    }

    @PostMapping("/mensajes")
    public String enviar(@PathVariable UUID uuid, @RequestParam(defaultValue = "") String texto,
                         @RequestParam(defaultValue = "0") long despuesDe, Model model) {
        Usuario yo = usuarioActual.obtener();
        Solicitud s = chat.pedido(yo, uuid);
        String error = null;
        try {
            chat.enviarTexto(yo, s, texto);
        } catch (ChatException e) {
            error = e.getMessage();
        }
        return nuevos(yo, s, despuesDe, error, model);
    }

    @PostMapping("/adjuntos")
    public String adjuntar(@PathVariable UUID uuid, @RequestParam(required = false) MultipartFile archivo,
                           @RequestParam(defaultValue = "") String categoria,
                           @RequestParam(defaultValue = "") String nota,
                           @RequestParam(defaultValue = "0") long despuesDe, Model model) {
        Usuario yo = usuarioActual.obtener();
        Solicitud s = chat.pedido(yo, uuid);
        String error = null;
        try {
            chat.adjuntar(yo, s, archivo, categoria, nota);
        } catch (ChatException e) {
            error = e.getMessage();
        }
        return nuevos(yo, s, despuesDe, error, model);
    }

    /** Un archivo del chat. Imágenes y PDF se abren en el navegador; nunca se sirven a terceros. */
    @GetMapping("/adjuntos/{mensajeId}")
    public ResponseEntity<FileSystemResource> archivo(@PathVariable UUID uuid, @PathVariable long mensajeId) {
        MensajeChat m = chat.adjunto(usuarioActual.obtener(), uuid, mensajeId);
        Path p = chat.archivo(m);
        if (!Files.isRegularFile(p)) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(m.getAdjuntoTipo()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(m.getAdjuntoNombre(), StandardCharsets.UTF_8).build().toString())
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePrivate())
                .body(new FileSystemResource(p));
    }

    private String nuevos(Usuario yo, Solicitud s, long despuesDe, String error, Model model) {
        List<MensajeChat> lista = chat.leer(yo, s, despuesDe);
        model.addAttribute("s", s);
        model.addAttribute("mensajes", lista);
        model.addAttribute("ultimoId", lista.isEmpty() ? despuesDe : lista.get(lista.size() - 1).getId());
        model.addAttribute("error", error);
        return "fragmentos/chat :: nuevos";
    }
}
