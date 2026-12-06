-- MarketS 2.0 (ver MS2version.md, fase 1): MarketS deja de procesar pagos. El pago y la
-- entrega se acuerdan directamente entre comprador y vendedor.
--   * vendedor_mercado_pago: tokens OAuth de Mercado Pago de cada vendedor.
--   * metodos_pago: tabla de una entidad que nunca se usó.
--   * pedidos.metodo_pago: todos los pedidos pasan a ser acuerdos directos con el vendedor.
DROP TABLE IF EXISTS vendedor_mercado_pago;
DROP TABLE IF EXISTS metodos_pago;
ALTER TABLE pedidos DROP COLUMN IF EXISTS metodo_pago;
