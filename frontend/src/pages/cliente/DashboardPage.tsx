import { useState, useEffect } from 'react'
import { Link } from 'react-router-dom'
import { getDashboardCliente } from '../../api/usuario'
import ReputacionBar from '../../components/ReputacionBar'
import Paginador from '../../components/Paginador'
import type { DashboardCliente } from '../../types'
import { buildImageUrl } from '../../utils/image'
import { formatMoneda } from '../../utils/formato'

// "Mi cuenta" del comprador: perfil, reputación y sus compras — las ventas que los vendedores
// registraron a su nombre desde las conversaciones (MarketS 2.0, ver MS2version.md).
export default function ClienteDashboardPage() {
  const [resumen, setResumen] = useState<DashboardCliente | null>(null)
  const [pagina, setPagina] = useState(0)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getDashboardCliente(pagina)
      .then(r => setResumen(r.data))
      .finally(() => setLoading(false))
  }, [pagina])

  if (loading && !resumen) {
    return (
      <div className="flex justify-center py-16">
        <div className="animate-spin rounded-full h-10 w-10 border-b-2 border-primary-600" />
      </div>
    )
  }

  if (!resumen) return <div className="text-center py-16 text-gray-500">Error al cargar datos</div>

  return (
    <div className="max-w-5xl mx-auto px-4 sm:px-6 lg:px-8 py-8">
      <h1 className="text-2xl font-bold text-gray-800 mb-6">Mi cuenta</h1>

      {/* Stats */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 mb-8">
        <div className="card text-center">
          <p className="text-3xl font-bold text-primary-600">{resumen.totalCompras}</p>
          <p className="text-sm text-gray-500 mt-1">Compras</p>
        </div>
        <div className="card text-center">
          <p className="text-3xl font-bold text-primary-600">{formatMoneda(resumen.gastoTotal)}</p>
          <p className="text-sm text-gray-500 mt-1">Gasto total</p>
        </div>
        <Link to="/mensajes" className="card text-center hover:text-primary-600">
          <p className="text-3xl">💬</p>
          <p className="text-sm text-gray-500 mt-1">Mis conversaciones</p>
        </Link>
      </div>

      {/* Perfil */}
      <div className="card mb-8">
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-lg font-semibold text-gray-800">Mi perfil</h2>
          <Link to="/cliente/editar-perfil" className="text-sm text-primary-600 hover:underline">
            Editar →
          </Link>
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-x-8 gap-y-2 text-sm mb-4">
          <div>
            <span className="text-gray-500">Usuario:</span>
            <span className="ml-2 font-medium">{resumen.perfil.username}</span>
          </div>
          <div>
            <span className="text-gray-500">Email:</span>
            <span className="ml-2 font-medium">{resumen.perfil.email}</span>
          </div>
          <div>
            <span className="text-gray-500">Teléfono:</span>
            <span className="ml-2 font-medium">{resumen.perfil.phone || '—'}</span>
          </div>
          <div>
            <span className="text-gray-500">Dirección:</span>
            <span className="ml-2 font-medium">{resumen.perfil.address || '—'}</span>
          </div>
          {resumen.perfil.city && (
            <div>
              <span className="text-gray-500">Ciudad:</span>
              <span className="ml-2 font-medium">{resumen.perfil.city}</span>
            </div>
          )}
        </div>
        <div className="pt-4 border-t border-gray-100">
          <ReputacionBar reputacion={resumen.reputacion} label="Tu reputación como comprador" />
        </div>
      </div>

      {/* Compras */}
      <h2 className="text-lg font-semibold text-gray-700 mb-1">Mis compras</h2>
      <p className="text-sm text-gray-500 mb-4">
        Aparecen aquí cuando el vendedor registra la venta en la conversación.
      </p>

      {resumen.compras.length === 0 ? (
        <div className="card text-center text-gray-500 text-sm">
          Todavía no tienes compras registradas.{' '}
          <Link to="/" className="text-primary-600 font-medium hover:underline">Explora los productos</Link>
          {' '}y escríbele al vendedor del que te interese.
        </div>
      ) : (
        <div className="flex flex-col gap-3">
          {resumen.compras.map(c => {
            const img = buildImageUrl(c.productoImagen)
            return (
              <div key={c.ventaId} className="card p-4 flex gap-4 items-center">
                <Link to={`/productos/${c.productoId}`} className="w-16 h-16 rounded-xl bg-gray-100 overflow-hidden flex-shrink-0">
                  {img && <img src={img} alt="" loading="lazy" className="w-full h-full object-contain" />}
                </Link>
                <div className="flex-1 min-w-0">
                  <Link to={`/productos/${c.productoId}`} className="font-medium text-gray-800 hover:text-primary-600 truncate block">
                    {c.productoNombre}
                  </Link>
                  <p className="text-xs text-gray-500">
                    Vendedor:{' '}
                    <Link to={`/vendedores/${c.vendedorId}`} className="text-primary-600 hover:underline">@{c.vendedorUsername}</Link>
                    {' · '}{new Date(c.fecha).toLocaleDateString('es-CO', { day: 'numeric', month: 'short', year: 'numeric' })}
                  </p>
                  <p className="text-sm text-gray-700">
                    {c.cantidad} × {formatMoneda(c.precioUnitario)} = <span className="font-semibold">{formatMoneda(c.total)}</span>
                  </p>
                </div>
                <div className="flex flex-col gap-1 items-end flex-shrink-0">
                  {!c.yaReseno ? (
                    <Link to={`/productos/${c.productoId}?foco=resenas`} className="btn-primary text-xs py-1.5 px-3">
                      Calificar
                    </Link>
                  ) : (
                    <span className="text-xs text-emerald-700">✓ Calificado</span>
                  )}
                  <Link to={`/mensajes?conversacion=${c.conversacionId}`} className="text-xs text-primary-600 hover:underline">
                    Ver conversación
                  </Link>
                </div>
              </div>
            )
          })}
          <div className="flex justify-center mt-2">
            <Paginador paginaActual={resumen.paginaActual} totalPaginas={resumen.totalPaginas} onCambiarPagina={setPagina} />
          </div>
        </div>
      )}
    </div>
  )
}
