import { useCallback, useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import {
  getBandeja, getConversacion, getMensajes, enviarMensaje,
  type ConversacionResumen,
} from '../api/conversaciones'
import ChatConversacion from '../components/ChatConversacion'
import PanelVentaConversacion from '../components/PanelVentaConversacion'
import { buildImageUrl } from '../utils/image'
import { formatMoneda } from '../utils/formato'
import { formatTiempoNotificacion } from '../utils/notificaciones'

const INTERVALO_BANDEJA_MS = 20_000

function Miniatura({ c, tamano = 'w-12 h-12' }: { c: ConversacionResumen; tamano?: string }) {
  const url = buildImageUrl(c.productoImagenThumb ?? c.productoImagen)
  return (
    <div className={`${tamano} rounded-xl bg-gray-100 overflow-hidden flex-shrink-0`}>
      {url
        ? <img src={url} alt="" loading="lazy" className="w-full h-full object-contain" />
        : <div className="w-full h-full flex items-center justify-center text-[10px] text-gray-400">Sin img</div>}
    </div>
  )
}

// Bandeja de mensajes: todas las conversaciones del usuario, como comprador (productos que le
// interesan) o como vendedor (interesados en sus productos). Reemplaza a "Pedidos recibidos".
export default function MensajesPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const seleccionadaId = searchParams.get('conversacion') ? Number(searchParams.get('conversacion')) : null

  const [conversaciones, setConversaciones] = useState<ConversacionResumen[]>([])
  const [pagina, setPagina] = useState(0)
  const [totalPaginas, setTotalPaginas] = useState(0)
  const [cargando, setCargando] = useState(true)
  // Detalle de la conversación abierta (incluye sus ventas); se pide aparte de la bandeja.
  const [detalle, setDetalle] = useState<ConversacionResumen | null>(null)

  // Refresca la primera página (orden y no leídos); las páginas extra cargadas con "Ver más"
  // se conservan.
  const refrescar = useCallback(async () => {
    try {
      const { data } = await getBandeja(0)
      setConversaciones(prev => {
        const nuevas = new Map(data.contenido.map(c => [c.id, c]))
        const resto = prev.filter(c => !nuevas.has(c.id))
        return [...data.contenido, ...resto]
      })
      setTotalPaginas(prev => Math.max(prev, data.totalPaginas))
    } catch { /* silencioso */ } finally {
      setCargando(false)
    }
  }, [])

  useEffect(() => {
    refrescar()
    const id = setInterval(refrescar, INTERVALO_BANDEJA_MS)
    return () => clearInterval(id)
  }, [refrescar])

  async function verMas() {
    const { data } = await getBandeja(pagina + 1)
    setConversaciones(prev => {
      const ids = new Set(prev.map(c => c.id))
      return [...prev, ...data.contenido.filter(c => !ids.has(c.id))]
    })
    setPagina(data.paginaActual)
    setTotalPaginas(data.totalPaginas)
  }

  const cargarDetalle = useCallback(() => {
    if (seleccionadaId == null) return
    getConversacion(seleccionadaId).then(r => setDetalle(r.data)).catch(() => setDetalle(null))
  }, [seleccionadaId])

  useEffect(() => { cargarDetalle() }, [cargarDetalle])

  const seleccionada = (detalle && detalle.id === seleccionadaId ? detalle : null)
    ?? conversaciones.find(c => c.id === seleccionadaId) ?? null

  function seleccionar(id: number | null) {
    setSearchParams(id == null ? {} : { conversacion: String(id) })
    // Al abrirla, sus mensajes se marcan como leídos en el backend.
    if (id != null) setConversaciones(prev => prev.map(c => c.id === id ? { ...c, noLeidos: 0 } : c))
  }

  return (
    <div className="max-w-6xl mx-auto px-4 sm:px-6 lg:px-8 py-8">
      <h1 className="text-2xl font-bold text-gray-800 mb-6">Mensajes</h1>

      <div className="card p-0 sm:p-0 overflow-hidden grid grid-cols-1 md:grid-cols-[320px_1fr] min-h-[520px]">
        {/* ── Lista de conversaciones ─────────────────────────────────────── */}
        <aside className={`border-r border-gray-100 flex flex-col ${seleccionadaId != null ? 'hidden md:flex' : 'flex'}`}>
          {cargando ? (
            <p className="text-sm text-gray-400 p-6 text-center">Cargando...</p>
          ) : conversaciones.length === 0 ? (
            <div className="p-6 text-center text-sm text-gray-500">
              <p className="mb-2">Todavía no tienes conversaciones.</p>
              <p>Cuando le escribas a un vendedor desde un producto, o alguien te escriba por uno tuyo, aparecerá aquí.</p>
              <Link to="/" className="btn-primary inline-block mt-4 text-sm">Ver productos</Link>
            </div>
          ) : (
            <ul className="flex-1 overflow-y-auto max-h-[640px]">
              {conversaciones.map(c => (
                <li key={c.id}>
                  <button
                    onClick={() => seleccionar(c.id)}
                    className={`w-full text-left flex gap-3 px-4 py-3 border-b border-gray-100 transition-colors ${
                      c.id === seleccionadaId ? 'bg-primary-50' : 'hover:bg-gray-50'
                    }`}
                  >
                    <Miniatura c={c} />
                    <div className="flex-1 min-w-0">
                      <div className="flex items-center justify-between gap-2">
                        <p className={`text-sm truncate ${c.noLeidos > 0 && c.id !== seleccionadaId ? 'font-bold text-gray-900' : 'font-medium text-gray-800'}`}>
                          @{c.otroUsername}
                        </p>
                        <span className="text-[11px] text-gray-400 flex-shrink-0">
                          {formatTiempoNotificacion(c.fechaUltimoMensaje)}
                        </span>
                      </div>
                      <p className="text-xs text-gray-500 truncate">
                        {c.soyVendedor ? 'Interesado en ' : ''}{c.productoNombre}
                      </p>
                      <div className="flex items-center justify-between gap-2">
                        <p className={`text-xs truncate ${c.noLeidos > 0 ? 'text-gray-800 font-medium' : 'text-gray-400'}`}>
                          {c.ultimoMensaje ?? ''}
                        </p>
                        {c.noLeidos > 0 && c.id !== seleccionadaId && (
                          <span className="bg-primary-600 text-white text-[10px] rounded-full min-w-5 h-5 px-1.5 flex items-center justify-center flex-shrink-0">
                            {c.noLeidos > 99 ? '99+' : c.noLeidos}
                          </span>
                        )}
                      </div>
                    </div>
                  </button>
                </li>
              ))}
              {pagina + 1 < totalPaginas && (
                <li className="p-3 text-center">
                  <button onClick={verMas} className="text-sm text-primary-600 hover:underline">Ver más conversaciones</button>
                </li>
              )}
            </ul>
          )}
        </aside>

        {/* ── Conversación seleccionada ───────────────────────────────────── */}
        <section className={`flex flex-col p-4 gap-3 ${seleccionadaId == null ? 'hidden md:flex' : 'flex'}`}>
          {seleccionadaId == null ? (
            <div className="flex-1 flex items-center justify-center text-sm text-gray-400">
              Elige una conversación para ver los mensajes.
            </div>
          ) : (
            <>
              <div className="flex items-center gap-3">
                <button
                  onClick={() => seleccionar(null)}
                  className="md:hidden btn-secondary text-sm py-1 px-3"
                  aria-label="Volver a la lista"
                >
                  ←
                </button>
                {seleccionada && (
                  <>
                    <Miniatura c={seleccionada} tamano="w-14 h-14" />
                    <div className="min-w-0 flex-1">
                      <Link to={`/productos/${seleccionada.productoId}`} className="font-semibold text-gray-800 hover:text-primary-600 truncate block">
                        {seleccionada.productoNombre}
                      </Link>
                      <p className="text-sm text-primary-600 font-semibold">{formatMoneda(seleccionada.productoPrecio)}</p>
                      <p className="text-xs text-gray-500">
                        {seleccionada.soyVendedor ? 'Interesado: ' : 'Vendedor: '}
                        {seleccionada.soyVendedor
                          ? <span className="font-medium">@{seleccionada.otroUsername}</span>
                          : <Link to={`/vendedores/${seleccionada.otroUsuarioId}`} className="font-medium text-primary-600 hover:underline">@{seleccionada.otroUsername}</Link>}
                        {!seleccionada.productoActivo && <span className="ml-2 text-red-500">· Producto no disponible</span>}
                      </p>
                    </div>
                  </>
                )}
              </div>
              {detalle && detalle.id === seleccionadaId && (
                <PanelVentaConversacion conversacion={detalle} onActualizar={() => { cargarDetalle(); refrescar() }} />
              )}
              <ChatConversacion
                key={seleccionadaId}
                claveHilo={`conversacion-${seleccionadaId}`}
                cargarPagina={page => getMensajes(seleccionadaId, page).then(r => r.data)}
                enviar={async contenido => {
                  await enviarMensaje(seleccionadaId, contenido)
                  refrescar()
                }}
                alturaClase="h-[380px]"
                autoFocus
              />
            </>
          )}
        </section>
      </div>
    </div>
  )
}
