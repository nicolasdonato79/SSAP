package com.stockautopartes.chat;

/** Un problema que se le muestra al usuario en el chat (texto vacío, archivo no permitido, etc.). */
public class ChatException extends RuntimeException {
    public ChatException(String mensaje) {
        super(mensaje);
    }
}
