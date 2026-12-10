-- Cada vendedor elige si los compradores ven sus precios. Por defecto NO: ven "USD ***".
-- El vendedor los carga igual (los usa para responder pedidos) y él siempre los ve.
ALTER TABLE usuario ADD COLUMN mostrar_precios BOOLEAN NOT NULL DEFAULT FALSE;

-- Al cambiar esa opción, los equipos tienen que volver a bajar los repuestos y pedidos de ese vendedor aunque las
-- filas no cambien. Con "SET LOCAL ssap.forzar_sync = 'on'" el trigger marca la fila como cambiada igual.
CREATE OR REPLACE FUNCTION sync_marcar_cambio() RETURNS TRIGGER
    LANGUAGE plpgsql AS $$
DECLARE
    ignorar TEXT[] := ARRAY['version', 'sync_xid', 'actualizado_en'] || TG_ARGV;
BEGIN
    IF TG_OP = 'UPDATE' AND (to_jsonb(NEW) - ignorar) = (to_jsonb(OLD) - ignorar)
       AND coalesce(current_setting('ssap.forzar_sync', true), '') <> 'on' THEN
        NEW.version := OLD.version;
        NEW.sync_xid := OLD.sync_xid;
        NEW.actualizado_en := OLD.actualizado_en;
        RETURN NEW;
    END IF;
    NEW.version := nextval('sync_version');
    NEW.sync_xid := pg_current_xact_id();
    NEW.actualizado_en := now();
    RETURN NEW;
END
$$;
