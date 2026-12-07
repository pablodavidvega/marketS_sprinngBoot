import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { getMensajesNoLeidos } from '../api/conversaciones'

const INTERVALO_MS = 60_000

// Ícono de "Mensajes" del navbar con el total de mensajes sin leer. Reemplaza al carrito.
// Se refresca cada minuto y al cambiar de página (p. ej. al salir de una conversación leída).
export default function MensajesNavLink() {
  const [noLeidos, setNoLeidos] = useState(0)
  const location = useLocation()

  useEffect(() => {
    let activo = true
    const cargar = () => getMensajesNoLeidos()
      .then(r => { if (activo) setNoLeidos(r.data.total) })
      .catch(() => {})
    cargar()
    const id = setInterval(cargar, INTERVALO_MS)
    return () => { activo = false; clearInterval(id) }
  }, [location.pathname, location.search])

  return (
    <Link
      to="/mensajes"
      title="Mensajes"
      className="relative flex items-center gap-1.5 px-2 py-2 text-gray-600 hover:text-primary-600"
    >
      <svg xmlns="http://www.w3.org/2000/svg" className="h-6 w-6 flex-shrink-0" fill="none" viewBox="0 0 24 24" stroke="currentColor">
        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2}
          d="M8 10h.01M12 10h.01M16 10h.01M9 16H5a2 2 0 01-2-2V6a2 2 0 012-2h14a2 2 0 012 2v8a2 2 0 01-2 2h-5l-5 5v-5z" />
      </svg>
      <span className="hidden sm:inline text-sm font-medium">Mensajes</span>
      {noLeidos > 0 && (
        <span className="absolute top-0 left-5 bg-primary-600 text-white text-[10px] rounded-full min-w-5 h-5 px-1 flex items-center justify-center">
          {noLeidos > 99 ? '99+' : noLeidos}
        </span>
      )}
    </Link>
  )
}
