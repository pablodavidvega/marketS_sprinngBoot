import api from './axios'

// Conversaciones por producto entre comprador y vendedor (ver ConversacionApiController).

export interface MensajeConversacion {
  id: number
  autorId: number
  autorUsername: string
  propio: boolean
  contenido: string
  fechaEnvio: string
  leido: boolean
}

export interface PaginaMensajes {
  conversacionId: number | null
  mensajes: MensajeConversacion[]
  page: number
  hayMasAntiguos: boolean
  // Solo en la respuesta desde el detalle del producto: el usuario es el vendedor.
  esMiProducto?: boolean
}

export interface VentaConversacion {
  id: number
  cantidad: number
  precioUnitario: number
  total: number
  fecha: string
  compradorCalificado: boolean
}

export interface ConversacionResumen {
  id: number
  productoId: number
  productoNombre: string
  productoPrecio: number
  productoImagen: string | null
  productoImagenThumb: string | null
  productoStock: number | null
  productoActivo: boolean
  soyVendedor: boolean
  otroUsuarioId: number
  otroUsername: string
  ultimoMensaje: string | null
  fechaUltimoMensaje: string
  noLeidos: number
  // Solo en GET /api/conversaciones/{id}
  ventas?: VentaConversacion[]
}

export interface BandejaResponse {
  contenido: ConversacionResumen[]
  paginaActual: number
  totalPaginas: number
  totalElementos: number
}

export const getBandeja = (page = 0, size = 30) =>
  api.get<BandejaResponse>('/api/conversaciones', { params: { page, size } })

export const getMensajesNoLeidos = () =>
  api.get<{ total: number }>('/api/conversaciones/no-leidos')

export const getConversacion = (id: number) =>
  api.get<ConversacionResumen>(`/api/conversaciones/${id}`)

export const getMensajes = (id: number, page = 0) =>
  api.get<PaginaMensajes>(`/api/conversaciones/${id}/mensajes`, { params: { page } })

export const enviarMensaje = (id: number, contenido: string) =>
  api.post<MensajeConversacion>(`/api/conversaciones/${id}/mensajes`, { contenido })

// Desde el detalle del producto: la conversación del comprador (vacía si aún no escribió).
export const getMensajesDeProducto = (productoId: number, page = 0) =>
  api.get<PaginaMensajes>(`/api/conversaciones/producto/${productoId}`, { params: { page } })

export const enviarMensajeDesdeProducto = (productoId: number, contenido: string) =>
  api.post<MensajeConversacion & { conversacionId: number }>(
    `/api/conversaciones/producto/${productoId}/mensajes`, { contenido })

// El vendedor registra que le vendió el producto al comprador de la conversación.
export const registrarVenta = (conversacionId: number, cantidad: number) =>
  api.post<{ ventaId: number; cantidad: number }>(`/api/conversaciones/${conversacionId}/ventas`, { cantidad })

export const calificarComprador = (ventaId: number, calificacion: number, comentario?: string) =>
  api.post(`/api/conversaciones/ventas/${ventaId}/calificar-comprador`, { calificacion, comentario })
