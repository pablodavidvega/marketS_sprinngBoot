import type { Notificacion } from '../types'

// Notificaciones de una conversación por producto (mensajes, encuentros, ventas): abren esa
// conversación en la bandeja de mensajes.
const TIPOS_CONVERSACION = new Set([
  'NUEVO_MENSAJE_CONVERSACION', 'RECORDATORIO_MENSAJE_SIN_RESPONDER', 'VENTA_REGISTRADA',
  'ENCUENTRO_PROPUESTO', 'ENCUENTRO_ACTUALIZADO', 'ENCUENTRO_CANCELADO', 'ENCUENTRO_CONFIRMADO',
])

// esVendedor: rol global del usuario, solo para el destino por defecto. Las notificaciones de
// pedidos (anteriores a MarketS 2.0) caen al default porque esas pantallas ya no existen.
export function destinoDeNotificacion(n: Notificacion, esVendedor: boolean): string {
  if (TIPOS_CONVERSACION.has(n.tipo)) {
    return n.conversacionId !== '' ? `/mensajes?conversacion=${n.conversacionId}` : '/mensajes'
  }
  switch (n.tipo) {
    case 'NUEVA_PREGUNTA':
    case 'PREGUNTA_RESPONDIDA':
    case 'RECORDATORIO_PREGUNTA_SIN_RESPONDER':
      return n.productoId !== '' ? `/productos/${n.productoId}?foco=preguntas` : '/'
    case 'STOCK_BAJO':
    case 'STOCK_DESCUENTO_FALLIDO':
      return '/vendedor/productos'
    default:
      return esVendedor ? '/vendedor' : '/mensajes'
  }
}

export function formatTiempoNotificacion(fechaStr: string) {
  const diff = Date.now() - new Date(fechaStr).getTime()
  const min  = Math.floor(diff / 60_000)
  const h    = Math.floor(diff / 3_600_000)
  const d    = Math.floor(diff / 86_400_000)
  if (min < 1)  return 'ahora'
  if (min < 60) return `hace ${min} min`
  if (h < 24)   return `hace ${h} h`
  return `hace ${d} d`
}
