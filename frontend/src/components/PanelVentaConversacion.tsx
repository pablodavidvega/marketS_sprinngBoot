import { useState } from 'react'
import { Link } from 'react-router-dom'
import { registrarVenta, calificarComprador, type ConversacionResumen, type VentaConversacion } from '../api/conversaciones'
import EncuentroConversacion from './EncuentroConversacion'
import Stars from './Stars'
import { formatMoneda } from '../utils/formato'

function mensajeError(err: unknown, porDefecto: string) {
  return (err as { response?: { data?: { error?: string } } })?.response?.data?.error || porDefecto
}

function CalificarComprador({ venta, onListo }: { venta: VentaConversacion; onListo: () => void }) {
  const [calificacion, setCalificacion] = useState(0)
  const [comentario, setComentario] = useState('')
  const [enviando, setEnviando] = useState(false)
  const [error, setError] = useState('')

  async function enviar(e: React.FormEvent) {
    e.preventDefault()
    if (calificacion === 0) { setError('Elige una calificación'); return }
    setEnviando(true)
    setError('')
    try {
      await calificarComprador(venta.id, calificacion, comentario.trim() || undefined)
      onListo()
    } catch (err) {
      setError(mensajeError(err, 'No se pudo guardar la calificación'))
    } finally {
      setEnviando(false)
    }
  }

  return (
    <form onSubmit={enviar} className="mt-2 flex flex-col gap-2">
      <p className="text-xs text-gray-600">¿Cómo fue tu experiencia con este comprador?</p>
      <Stars value={calificacion} interactive onChange={setCalificacion} />
      <input
        value={comentario}
        onChange={e => setComentario(e.target.value)}
        maxLength={500}
        placeholder="Comentario (opcional)"
        className="input text-sm"
      />
      {error && <p className="text-xs text-red-600">{error}</p>}
      <button type="submit" disabled={enviando} className="btn-primary text-xs py-1.5 w-fit">
        {enviando ? 'Guardando...' : 'Calificar comprador'}
      </button>
    </form>
  )
}

interface Props {
  conversacion: ConversacionResumen
  onActualizar: () => void
}

// Acciones de una conversación debajo del encabezado en "Mensajes": registrar la venta (solo el
// vendedor), calificar al comprador o el producto, y acordar un encuentro para la entrega.
export default function PanelVentaConversacion({ conversacion: c, onActualizar }: Props) {
  const ventas = c.ventas ?? []
  const stock = c.productoStock
  const [abierto, setAbierto] = useState(false)
  const [cantidad, setCantidad] = useState(1)
  const [registrando, setRegistrando] = useState(false)
  const [error, setError] = useState('')
  const [verEncuentro, setVerEncuentro] = useState(false)

  const sinStock = stock != null && stock <= 0

  async function handleRegistrar() {
    setRegistrando(true)
    setError('')
    try {
      await registrarVenta(c.id, cantidad)
      setAbierto(false)
      setCantidad(1)
      onActualizar()
    } catch (err) {
      setError(mensajeError(err, 'No se pudo registrar la venta'))
    } finally {
      setRegistrando(false)
    }
  }

  return (
    <div className="flex flex-col gap-3">
      {/* Ventas registradas */}
      {ventas.length > 0 && (
        <div className="rounded-xl bg-emerald-50 border border-emerald-200 p-3 text-sm">
          {ventas.map(v => (
            <div key={v.id} className="py-1 first:pt-0 last:pb-0">
              <p className="text-emerald-800 font-medium">
                ✓ {c.soyVendedor ? `Vendido a @${c.otroUsername}` : 'Compraste este producto'}
                {' · '}{v.cantidad} {v.cantidad === 1 ? 'unidad' : 'unidades'} · {formatMoneda(v.total)}
                <span className="text-emerald-700/70 font-normal">
                  {' · '}{new Date(v.fecha).toLocaleDateString('es-CO', { day: 'numeric', month: 'short' })}
                </span>
              </p>
              {c.soyVendedor && !v.compradorCalificado && (
                <CalificarComprador venta={v} onListo={onActualizar} />
              )}
            </div>
          ))}
          {!c.soyVendedor && (
            <Link to={`/productos/${c.productoId}?foco=resenas`} className="text-xs text-primary-600 font-medium hover:underline">
              Calificar el producto →
            </Link>
          )}
        </div>
      )}

      <div className="flex flex-wrap gap-2">
        {/* Registrar venta (vendedor) */}
        {c.soyVendedor && c.productoActivo && !abierto && (
          <button
            onClick={() => setAbierto(true)}
            disabled={sinStock}
            className="btn-success text-xs py-1.5 px-3"
            title={sinStock ? 'El producto no tiene stock' : undefined}
          >
            {ventas.length > 0 ? 'Registrar otra venta' : `Marcar como vendido a @${c.otroUsername}`}
          </button>
        )}
        <button
          onClick={() => setVerEncuentro(v => !v)}
          className="btn-secondary text-xs py-1.5 px-3"
        >
          📍 {verEncuentro ? 'Ocultar encuentro' : 'Encuentro para la entrega'}
        </button>
      </div>

      {abierto && (
        <div className="rounded-xl border border-gray-200 p-3 flex flex-col gap-2 text-sm">
          <p className="text-gray-700">
            Registra la venta cuando ya acordaron el pago y la entrega. Se descuenta del stock y
            ambos podrán calificarse.
          </p>
          <label className="flex items-center gap-2 text-gray-700">
            Unidades:
            <input
              type="number"
              min={1}
              max={stock ?? undefined}
              value={cantidad}
              onChange={e => setCantidad(Math.max(1, Number(e.target.value) || 1))}
              className="input w-20 text-sm"
            />
            {stock != null && <span className="text-xs text-gray-400">de {stock} disponibles</span>}
          </label>
          {error && <p className="text-xs text-red-600">{error}</p>}
          <div className="flex gap-2">
            <button onClick={handleRegistrar} disabled={registrando} className="btn-success text-xs py-1.5 px-3">
              {registrando ? 'Registrando...' : 'Confirmar venta'}
            </button>
            <button onClick={() => { setAbierto(false); setError('') }} className="btn-secondary text-xs py-1.5 px-3">
              Cancelar
            </button>
          </div>
        </div>
      )}

      {verEncuentro && (
        <EncuentroConversacion conversacionId={c.id} ventaRegistrada={ventas.length > 0} />
      )}
    </div>
  )
}
