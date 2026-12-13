import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { getMensajesDeProducto, enviarMensajeDesdeProducto } from '../api/conversaciones'
import ChatConversacion from './ChatConversacion'

interface Props {
  productoId: number
  vendedorUsername?: string | null
}

// Bloque "Contactar al vendedor" del detalle del producto: el comprador le escribe al vendedor
// sin salir de la página. La conversación se crea con el primer mensaje y después sigue
// también desde la bandeja "Mensajes".
export default function ContactarVendedor({ productoId, vendedorUsername }: Props) {
  const { isAuthenticated, hasRole } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [esMiProducto, setEsMiProducto] = useState<boolean | null>(null)

  const bloqueadoPorRol = hasRole('ADMIN') || hasRole('MODERADOR')

  useEffect(() => {
    if (!isAuthenticated || bloqueadoPorRol) return
    setEsMiProducto(null)
    getMensajesDeProducto(productoId)
      .then(r => setEsMiProducto(!!r.data.esMiProducto))
      .catch(() => setEsMiProducto(false))
  }, [productoId, isAuthenticated, bloqueadoPorRol])

  const titulo = (
    <h2 className="text-base font-semibold text-gray-800 flex items-center gap-2">
      <svg className="w-5 h-5 text-primary-600" fill="none" viewBox="0 0 24 24" stroke="currentColor">
        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2}
          d="M8 10h.01M12 10h.01M16 10h.01M9 16H5a2 2 0 01-2-2V6a2 2 0 012-2h14a2 2 0 012 2v8a2 2 0 01-2 2h-5l-5 5v-5z" />
      </svg>
      {vendedorUsername ? `Escríbele a @${vendedorUsername}` : 'Contactar al vendedor'}
    </h2>
  )

  if (!isAuthenticated) {
    return (
      <div className="flex flex-col gap-3 mt-2">
        {titulo}
        <p className="text-sm text-gray-500">Pregúntale por el producto y acuerden el pago y la entrega.</p>
        <button
          onClick={() => navigate('/login', { state: { from: location.pathname + location.search } })}
          className="btn-primary w-full"
        >
          Inicia sesión para escribirle
        </button>
      </div>
    )
  }

  if (bloqueadoPorRol) {
    return (
      <div className="bg-blue-50 border border-blue-200 text-blue-700 text-sm rounded-xl p-3 mt-2">
        Tu cuenta es de {hasRole('ADMIN') ? 'administrador' : 'moderador'} y no puede contactar vendedores.
      </div>
    )
  }

  if (esMiProducto === null) {
    return <div className="h-24 rounded-2xl bg-gray-100 animate-pulse mt-2" />
  }

  if (esMiProducto) {
    return (
      <div className="bg-gray-50 border border-gray-200 text-gray-600 text-sm rounded-xl p-3 mt-2">
        Este es tu producto. Los mensajes de los interesados te llegan a{' '}
        <Link to="/mensajes" className="text-primary-600 font-medium hover:underline">Mensajes</Link>.
      </div>
    )
  }

  return (
    <div className="flex flex-col gap-3 mt-2">
      {titulo}
      <ChatConversacion
        claveHilo={`producto-${productoId}`}
        cargarPagina={page => getMensajesDeProducto(productoId, page).then(r => r.data)}
        enviar={async contenido => { await enviarMensajeDesdeProducto(productoId, contenido) }}
        placeholder="Escribe tu pregunta..."
        textoInicial="Hola, ¿sigue disponible?"
        textoVacio="Pregúntale lo que necesites y acuerden el pago y la entrega."
        alturaClase="h-56"
        compactoSinMensajes
      />
    </div>
  )
}
