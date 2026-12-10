package com.stockautopartes.chat;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MensajeChatRepository extends JpaRepository<MensajeChat, Long> {

    List<MensajeChat> findBySolicitud_IdAndIdGreaterThanOrderByIdAsc(Long solicitudId, Long despuesDe);

    /** Mensajes sin leer de este usuario, por pedido aceptado: filas {solicitud_id, cantidad}. */
    @Query(value = """
            SELECT m.solicitud_id, count(*)
            FROM mensaje_chat m
            JOIN solicitud s ON s.id = m.solicitud_id
            LEFT JOIN chat_lectura l ON l.solicitud_id = m.solicitud_id AND l.usuario_id = :u
            WHERE (s.comprador_id = :u OR s.vendedor_id = :u)
              AND s.estado = 'ACEPTADA'
              AND (m.autor_id IS NULL OR m.autor_id <> :u)
              AND m.id > COALESCE(l.ultimo_leido_id, 0)
            GROUP BY m.solicitud_id
            """, nativeQuery = true)
    List<Object[]> sinLeerPorPedido(@Param("u") long usuarioId);

    /** Registra que este usuario leyó hasta este mensaje (nunca retrocede). */
    @Modifying
    @Query(value = """
            INSERT INTO chat_lectura (solicitud_id, usuario_id, ultimo_leido_id) VALUES (:s, :u, :m)
            ON CONFLICT (solicitud_id, usuario_id)
            DO UPDATE SET ultimo_leido_id = GREATEST(chat_lectura.ultimo_leido_id, EXCLUDED.ultimo_leido_id)
            """, nativeQuery = true)
    void marcarLeido(@Param("s") long solicitudId, @Param("u") long usuarioId, @Param("m") long mensajeId);
}
