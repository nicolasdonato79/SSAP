-- Issue #10: chat entre comprador y vendedor una vez aceptado el pedido.
-- Todo el trato queda registrado acá (mensajes y comprobantes de pago y de envío): los mensajes no se
-- editan ni se borran. Los archivos se guardan en disco (app.chat.carpeta-adjuntos); acá va su ubicación
-- y su huella SHA-256, para poder probar que un comprobante no cambió.

CREATE TABLE mensaje_chat (
    id             BIGSERIAL PRIMARY KEY,
    solicitud_id   BIGINT       NOT NULL REFERENCES solicitud (id) ON DELETE CASCADE,
    autor_id       BIGINT       REFERENCES usuario (id),          -- NULL = mensaje del sistema
    tipo           VARCHAR(20)  NOT NULL CHECK (tipo IN ('TEXTO', 'ADJUNTO', 'SISTEMA')),
    categoria      VARCHAR(20)  CHECK (categoria IN ('PAGO', 'ENVIO', 'OTRO')),
    texto          VARCHAR(2000),
    adjunto_nombre VARCHAR(255),
    adjunto_tipo   VARCHAR(100),
    adjunto_bytes  BIGINT,
    adjunto_ruta   VARCHAR(300),
    adjunto_sha256 CHAR(64),
    creado_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_mensaje_con_contenido CHECK (
        (tipo = 'ADJUNTO' AND adjunto_ruta IS NOT NULL AND autor_id IS NOT NULL)
        OR (tipo = 'TEXTO' AND texto IS NOT NULL AND autor_id IS NOT NULL)
        OR (tipo = 'SISTEMA' AND texto IS NOT NULL AND autor_id IS NULL))
);
CREATE INDEX ix_mensaje_chat_solicitud ON mensaje_chat (solicitud_id, id);

-- Hasta qué mensaje leyó cada uno (para el contador de no leídos).
CREATE TABLE chat_lectura (
    solicitud_id    BIGINT NOT NULL REFERENCES solicitud (id) ON DELETE CASCADE,
    usuario_id      BIGINT NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    ultimo_leido_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (solicitud_id, usuario_id)
);

-- "Trato cerrado: 3 u. a USD 50,00 c/u. Total USD 150,00."
CREATE OR REPLACE FUNCTION texto_trato_cerrado(s solicitud) RETURNS TEXT
    LANGUAGE sql STABLE AS $$
SELECT CASE WHEN p IS NULL
            THEN 'Trato cerrado: ' || s.cantidad || ' u. de ' || s.codigo || ', precio a acordar en este chat.'
            ELSE 'Trato cerrado: ' || s.cantidad || ' u. de ' || s.codigo || ' a USD '
                 || replace(to_char(p, 'FM999999990.00'), '.', ',') || ' c/u. Total USD '
                 || replace(to_char(p * s.cantidad, 'FM999999990.00'), '.', ',') || '.'
       END
FROM (SELECT COALESCE(s.precio_contraoferta, s.precio_oferta, s.precio_usd) AS p) x
$$;

-- Al quedar ACEPTADO (por la web o por la app sin conexión) el chat arranca con el resumen del trato.
CREATE OR REPLACE FUNCTION chat_abrir_al_aceptar() RETURNS TRIGGER
    LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO mensaje_chat (solicitud_id, tipo, texto) VALUES (NEW.id, 'SISTEMA', texto_trato_cerrado(NEW));
    RETURN NEW;
END
$$;

CREATE TRIGGER tr_chat_abrir_al_aceptar
    AFTER UPDATE OF estado ON solicitud
    FOR EACH ROW
    WHEN (NEW.estado = 'ACEPTADA' AND OLD.estado IS DISTINCT FROM 'ACEPTADA')
    EXECUTE FUNCTION chat_abrir_al_aceptar();

-- Los pedidos ya aceptados también tienen su chat
INSERT INTO mensaje_chat (solicitud_id, tipo, texto, creado_en)
SELECT s.id, 'SISTEMA', texto_trato_cerrado(s), COALESCE(s.actualizada_en, s.creada_en)
FROM solicitud s WHERE s.estado = 'ACEPTADA';
