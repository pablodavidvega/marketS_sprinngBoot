-- MarketS 2.0 (ver MS2version.md, fase 2): conversaciones por producto entre comprador y
-- vendedor, que reemplazan al chat atado a un pedido.
CREATE TABLE conversacion (
    id                   BIGSERIAL PRIMARY KEY,
    producto_id          BIGINT       NOT NULL REFERENCES producto (id) ON DELETE CASCADE,
    comprador_id         BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    vendedor_id          BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    fecha_creacion       TIMESTAMP(6) NOT NULL,
    fecha_ultimo_mensaje TIMESTAMP(6) NOT NULL,
    ultimo_mensaje       VARCHAR(200),
    CONSTRAINT uk_conversacion_producto_comprador UNIQUE (producto_id, comprador_id)
);
CREATE INDEX idx_conversacion_comprador ON conversacion (comprador_id, fecha_ultimo_mensaje);
CREATE INDEX idx_conversacion_vendedor ON conversacion (vendedor_id, fecha_ultimo_mensaje);

CREATE TABLE mensaje_conversacion (
    id              BIGSERIAL PRIMARY KEY,
    conversacion_id BIGINT       NOT NULL REFERENCES conversacion (id) ON DELETE CASCADE,
    autor_id        BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    contenido       TEXT         NOT NULL,
    fecha_envio     TIMESTAMP(6) NOT NULL,
    leido           BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_mensaje_conversacion_fecha ON mensaje_conversacion (conversacion_id, fecha_envio);

ALTER TABLE notificacion ADD COLUMN conversacion_id BIGINT;

-- Mismo criterio que V3/V4: el backend se conecta con un rol que no pasa por RLS, y así la
-- API pública de Supabase no expone estas tablas.
ALTER TABLE conversacion ENABLE ROW LEVEL SECURITY;
ALTER TABLE mensaje_conversacion ENABLE ROW LEVEL SECURITY;
