-- MarketS 2.0 (ver MS2version.md, fase 2b): se eliminan carrito y pedidos. Las ventas las
-- registra el vendedor desde una conversación por producto (tabla venta), y encuentros y
-- calificaciones de comprador pasan a colgar de la conversación y de la venta.
-- Todos los datos de producción eran de prueba, así que las tablas viejas se borran sin migrar.

DROP TABLE IF EXISTS chat_mensajes CASCADE;
DROP TABLE IF EXISTS resoluciones_venta_externa CASCADE;
DROP TABLE IF EXISTS domicilios CASCADE;
DROP TABLE IF EXISTS encuentros CASCADE;
DROP TABLE IF EXISTS resenas_comprador CASCADE;
DROP TABLE IF EXISTS detalle_pedido CASCADE;
DROP TABLE IF EXISTS pedidos CASCADE;

CREATE TABLE venta (
    id              BIGSERIAL PRIMARY KEY,
    conversacion_id BIGINT           NOT NULL REFERENCES conversacion (id) ON DELETE CASCADE,
    producto_id     BIGINT           NOT NULL REFERENCES producto (id) ON DELETE CASCADE,
    comprador_id    BIGINT           NOT NULL REFERENCES users (id),
    vendedor_id     BIGINT           NOT NULL REFERENCES users (id),
    cantidad        INTEGER          NOT NULL,
    precio_unitario DOUBLE PRECISION NOT NULL,
    fecha           TIMESTAMP(6)     NOT NULL
);
CREATE INDEX idx_venta_vendedor_fecha ON venta (vendedor_id, fecha);
CREATE INDEX idx_venta_comprador ON venta (comprador_id);
CREATE INDEX idx_venta_producto ON venta (producto_id);

CREATE TABLE encuentros (
    id                  BIGSERIAL PRIMARY KEY,
    conversacion_id     BIGINT       NOT NULL REFERENCES conversacion (id) ON DELETE CASCADE,
    propuesto_por_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    lugar               VARCHAR(255) NOT NULL,
    fecha_hora          TIMESTAMP(6) NOT NULL,
    nota                TEXT,
    estado              VARCHAR(20)  NOT NULL,
    fecha_creacion      TIMESTAMP(6) NOT NULL,
    fecha_actualizacion TIMESTAMP(6),
    CONSTRAINT uk_encuentros_conversacion UNIQUE (conversacion_id)
);

CREATE TABLE resenas_comprador (
    id           BIGSERIAL PRIMARY KEY,
    venta_id     BIGINT       NOT NULL REFERENCES venta (id) ON DELETE CASCADE,
    vendedor_id  BIGINT       NOT NULL REFERENCES users (id),
    comprador_id BIGINT       NOT NULL REFERENCES users (id),
    calificacion INTEGER      NOT NULL,
    comentario   VARCHAR(500),
    fecha        TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_resenas_comprador_venta UNIQUE (venta_id)
);

ALTER TABLE venta ENABLE ROW LEVEL SECURITY;
ALTER TABLE encuentros ENABLE ROW LEVEL SECURITY;
ALTER TABLE resenas_comprador ENABLE ROW LEVEL SECURITY;
