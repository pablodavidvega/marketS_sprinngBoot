// Estados posibles de un pedido: color del badge y explicación para el usuario.
// Compartido entre las vistas de pedidos de vendedor y cliente para no duplicar
// la lista ni arriesgarse a que las explicaciones queden desincronizadas.
//
// MarketS ya no procesa pagos (ver MS2version.md): todo pedido es una solicitud de compra que
// el comprador envía al vendedor. El pago y la entrega se acuerdan entre ellos, y el vendedor
// marca después si la venta se concretó o no.
//
// PENDIENTE solo existe un instante mientras se registra la solicitud (si el servidor se cae
// justo ahí, PedidoExpiracionService lo cancela en 1 h). RECHAZADO es el resultado de esa
// cancelación automática.
export const ESTADO_COLOR: Record<string, string> = {
  PENDIENTE: 'bg-yellow-100 text-yellow-700',
  RECHAZADO: 'bg-red-100 text-red-700',
  ACORDADO_EXTERNO: 'bg-blue-100 text-blue-700',
  COMPLETADO_EXTERNO: 'bg-green-100 text-green-700',
  RECHAZADO_EXTERNO: 'bg-red-100 text-red-700',
}

// Texto técnico por estado real — usado tal cual en el panel de moderador.
export const ESTADO_INFO: Record<string, string> = {
  PENDIENTE: 'La solicitud se está registrando. Si queda así 1 hora, se cancela sola.',
  RECHAZADO: 'La solicitud no se pudo registrar y se canceló automáticamente.',
  ACORDADO_EXTERNO: 'Solicitud enviada al vendedor. Comprador y vendedor coordinan pago y entrega; falta que el vendedor confirme si la venta se concretó.',
  COMPLETADO_EXTERNO: 'El vendedor confirmó que la venta se realizó.',
  RECHAZADO_EXTERNO: 'El vendedor indicó que la venta no se realizó.',
}

// Etiqueta amigable para las vistas de comprador/vendedor.
export const ESTADO_LABEL: Record<string, string> = {
  PENDIENTE: 'Registrando solicitud',
  RECHAZADO: 'Cancelado',
  ACORDADO_EXTERNO: 'Por coordinar con el vendedor',
  COMPLETADO_EXTERNO: 'Venta realizada',
  RECHAZADO_EXTERNO: 'Venta no realizada',
}

// Explicación corta por estado, para el tooltip del badge en las mismas vistas.
export const ESTADO_LABEL_INFO: Record<string, string> = {
  PENDIENTE: 'La solicitud se está registrando; si no se completa, se cancela sola.',
  RECHAZADO: 'La solicitud no se pudo registrar. Podés intentar de nuevo desde el carrito.',
  ACORDADO_EXTERNO: 'Coordiná el pago y la entrega por chat; el vendedor confirmará cuando la venta se concrete.',
  COMPLETADO_EXTERNO: 'El vendedor confirmó que la venta se realizó.',
  RECHAZADO_EXTERNO: 'El vendedor indicó que la venta no se realizó.',
}

// Filas del desplegable "¿Qué significa cada estado?" en comprador/vendedor, en el orden en que
// conviene leerlas.
export const ESTADO_LEYENDA: { label: string; color: string; texto: string }[] = [
  { label: ESTADO_LABEL.ACORDADO_EXTERNO, color: ESTADO_COLOR.ACORDADO_EXTERNO, texto: ESTADO_LABEL_INFO.ACORDADO_EXTERNO },
  { label: ESTADO_LABEL.COMPLETADO_EXTERNO, color: ESTADO_COLOR.COMPLETADO_EXTERNO, texto: ESTADO_LABEL_INFO.COMPLETADO_EXTERNO },
  { label: ESTADO_LABEL.RECHAZADO_EXTERNO, color: ESTADO_COLOR.RECHAZADO_EXTERNO, texto: ESTADO_LABEL_INFO.RECHAZADO_EXTERNO },
  { label: ESTADO_LABEL.RECHAZADO, color: ESTADO_COLOR.RECHAZADO, texto: ESTADO_LABEL_INFO.RECHAZADO },
]
