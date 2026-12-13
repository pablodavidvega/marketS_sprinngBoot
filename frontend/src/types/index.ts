export interface AuthResponse {
  email: string
  role: string
  token: string
  debeCambiarPassword?: boolean
}

export interface GoogleLoginResponse {
  needsCompletion: boolean
  email?: string
  role?: string
  token?: string
  nombreSugerido?: string
  pendingToken?: string
  requiereInvitacion?: boolean
}

export interface VendedorEstadisticas {
  id: number
  username: string
  email: string
  totalProductos: number
  totalUnidades: number
  gananciaTotal: number
  comisionTotal: number
  ingresosTotal: number
}

export interface PerfilUsuario {
  id: number
  username: string
  email: string
  phone: string
  address: string
  rol: string
  city?: string
  createdAt: string
  passwordEstablecida?: boolean
  recibirNovedades?: boolean
}

export interface TallaStock {
  talla: string
  stock: number
}

export interface Producto {
  id: number
  nombre: string
  precio: number
  descripcion: string
  imagen: string | null
  // Miniatura (~480 px) de la imagen principal; null en productos subidos antes de que existiera
  imagenThumb?: string | null
  imagen2: string | null
  imagen3: string | null
  video: string | null
  stock: number
  estadoProducto: string
  activo: boolean
  fechaAgregacion: string
  categoriaId: number | null
  categoriaNombre: string | null
  marcaId: number | null
  marcaNombre: string | null
  vendedorId?: number | null
  vendedorUsername?: string | null
  tallas: TallaStock[]
  promedioCalificacion?: number | null
  totalResenas?: number | null
  totalVendido?: number | null
  reputacionVendedor?: Reputacion | null
}

export interface EnlaceSocial {
  etiqueta: string
  url: string
}

export interface PerfilVendedor {
  id: number
  username: string
  miembroDesde: string
  totalProductos: number
  city?: string | null
  reputacion: Reputacion
  totalVentas: number
  unidadesVendidas: number
  enlaces: EnlaceSocial[]
}

export interface PuntoSemana {
  semana: string
  total: number
}

export interface EmbudoAdmin {
  totalRegistrados: number
  totalVendedores: number
  totalPublicaron: number
  totalCompraron: number
  conversacionesElegibles: number
  conversacionesSinVenta: number
  tasaConversacionesSinVenta: number | null
  diasPromedioRegistroAPublicacion: number | null
  registrosPorSemana: PuntoSemana[]
}

export interface PuntoSemanaTransaccion {
  semana: string
  total: number
  monto: number
}

export interface EstadisticasComunidad {
  totalRegistrados: number
  totalTransaccionaron: number
  tasaAdopcion: number | null
  totalTransacciones: number
  gmvTotal: number
  totalFavoritos: number
  totalEncuentros: number
  transaccionesPorSemana: PuntoSemanaTransaccion[]
}

export interface Categoria {
  id: number
  nombre: string
}

export interface CategoriaAdmin {
  id: number
  nombreCategoria: string
  totalProductos: number
}

export interface BannerSlide {
  id: number
  imagen: string
  imagenMobile: string | null
  texto: string
  enlace: string
  orden: number
  activo: boolean
  fechaCreacion: string
}

export interface CarritoItem {
  productoId: number
  nombre: string
  precio: number
  imagen: string | null
  cantidad: number
  stock: number
  vendedorId: number | null
  vendedorUsername: string | null
}

export interface Reputacion {
  estado: 'NUEVO' | 'CALCULADA'
  score: number | null
  nivel: 'BAJA' | 'REGULAR' | 'BUENA' | 'MUY_BUENA' | 'EXCELENTE' | null
  promedioEstrellas: number | null
  totalCalificaciones: number
  tasaExito: number | null
  transaccionesResueltas: number
}

// Compra = venta registrada por el vendedor a nombre del comprador (ver Venta en el backend).
export interface Compra {
  ventaId: number
  conversacionId: number
  productoId: number
  productoNombre: string
  productoImagen: string | null
  vendedorId: number
  vendedorUsername: string
  cantidad: number
  precioUnitario: number
  total: number
  fecha: string
  yaReseno: boolean
}

export interface DashboardCliente {
  perfil: PerfilUsuario
  compras: Compra[]
  paginaActual: number
  totalPaginas: number
  totalCompras: number
  gastoTotal: number
  reputacion: Reputacion
}

export interface DashboardAdmin {
  totalUsuarios: number
  totalClientes: number
  totalVendedores: number
  totalModeradores: number
  totalAdmins: number
  totalProductos: number
  productosActivos: number
  totalVentas: number
  totalConversaciones: number
  reputacionVendedores: Record<string, number>
  reputacionCompradores: Record<string, number>
  totalFavoritos: number
  // Mapa vacío ({}) cuando todavía nadie ha guardado ningún favorito.
  productoMasGuardado: Partial<{ id: number; nombre: string; totalFavoritos: number }>
}

export interface DashboardVendedor {
  gananciaTotal: number
  totalVentas: number
  totalProductos: number
  reputacion: Reputacion
}

export interface Resena {
  id: number
  calificacion: number
  comentario: string | null
  compradorUsername: string
  fecha: string
}

export interface ResenasResponse {
  promedio: number
  total: number
  puedeResenar: boolean
  yaReseno: boolean
  resenas: Resena[]
  paginaActual: number
  totalPaginas: number
}

export interface SugerenciaProducto {
  id: number
  nombre: string
  precio: number
  imagen: string | null
  categoriaNombre: string | null
}

export interface VendedorProductosResponse {
  contenido: Producto[]
  paginaActual: number
  totalPaginas: number
  totalElementos: number
}

export interface ContactoResponse {
  id: number
  nombre: string
  email: string
  tipoSolicitud: string
  asunto: string
  mensaje: string
  estado: 'PENDIENTE' | 'EN_PROCESO' | 'RESUELTO'
  respuesta: string | null
  fechaCreacion: string
  fechaRespuesta: string | null
  usuarioUsername: string | null
}

export interface AdminContactoData {
  solicitudes: ContactoResponse[]
  total: number
  pendientes: number
  enProceso: number
  resueltos: number
}

export interface ResultadoCarga {
  total: number
  correctos: number
  fallidos: number
  errores: string[]
}

export interface Invitacion {
  id: number
  token: string
  descripcion: string
  activo: boolean
  vigente: boolean
  usosActuales: number
  maxUsos: number | ''
  fechaExpiracion: string
  fechaCreacion: string
}

export interface ConfigRegistro {
  modo: 'ABIERTO' | 'DOMINIO' | 'INVITACION' | 'DOMINIO_O_INVITACION'
  dominio: string
}

export interface EstadoRegistro {
  modo: string
  dominioPermitido: string
  registroAbierto: boolean
}

export interface ValidacionInvitacion {
  valido: boolean
  descripcion?: string
  mensaje: string
}

export interface Notificacion {
  id: number
  mensaje: string
  tipo: string
  leida: boolean
  fechaCreacion: string
  pedidoId: number | ''
  productoId: number | ''
  vendedorId: number | ''
  rolDestino: 'COMPRADOR' | 'VENDEDOR' | ''
  conversacionId: number | ''
}

export interface NotificacionesResponse {
  items: Notificacion[]
  noLeidas: number
}

export interface NotificacionesTodasResponse {
  contenido: Notificacion[]
  paginaActual: number
  totalPaginas: number
  totalElementos: number
}

export interface Encuentro {
  id: number
  lugar: string
  fechaHora: string
  nota: string | null
  estado: 'PENDIENTE' | 'CONFIRMADO'
  propuestoPorId: number
  propuestoPorUsername: string
  puedeConfirmar: boolean
}

export interface Pregunta {
  id: number
  contenido: string
  usuarioUsername: string
  fechaPregunta: string
  respuesta: string | null
  fechaRespuesta: string | null
}

export interface PreguntasResponse {
  total: number
  puedeResponder: boolean
  // true si quien mira es el vendedor del producto: no puede hacerse preguntas a sí mismo.
  esMiProducto?: boolean
  preguntas: Pregunta[]
  paginaActual: number
  totalPaginas: number
}

export interface ReporteCatalogo {
  totalProductos: number
  totalCategorias: number
  totalMarcas: number
  promedioPrecio: number
  promedioStock: number
  nombresCategorias: string[]
  totalesCategorias: number[]
}
