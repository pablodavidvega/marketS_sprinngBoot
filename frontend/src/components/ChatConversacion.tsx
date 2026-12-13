import { useState, useEffect, useCallback, useRef } from 'react'
import type { MensajeConversacion, PaginaMensajes } from '../api/conversaciones'

const INTERVALO_MS = 10_000

// Combina los mensajes ya cargados con una tanda nueva (polling o "cargar anteriores"),
// deduplicando por id y ordenando por fecha.
function fusionar(previos: MensajeConversacion[], tanda: MensajeConversacion[]): MensajeConversacion[] {
  const mapa = new Map(previos.map(m => [m.id, m]))
  for (const m of tanda) mapa.set(m.id, m)
  return Array.from(mapa.values()).sort((a, b) => a.fechaEnvio.localeCompare(b.fechaEnvio))
}

interface Props {
  // Trae una página de mensajes (0 = los más recientes).
  cargarPagina: (page: number) => Promise<PaginaMensajes>
  enviar: (contenido: string) => Promise<void>
  // Cambia cuando el hilo es otro (p. ej. otra conversación en la bandeja): reinicia el estado.
  claveHilo: string
  placeholder?: string
  // Mensaje sugerido que queda escrito (y editable) en la casilla cuando el hilo todavía no
  // tiene mensajes, listo para enviar.
  textoInicial?: string
  textoVacio?: string
  alturaClase?: string
  // Mientras el hilo no tiene mensajes, el área de la conversación se reduce a una línea en vez
  // de ocupar toda su altura (útil en el detalle del producto, antes del primer mensaje).
  compactoSinMensajes?: boolean
  autoFocus?: boolean
}

// Chat de una conversación por producto. Se usa en el detalle del producto (comprador) y en
// la bandeja de mensajes (ambas partes).
export default function ChatConversacion({
  cargarPagina, enviar, claveHilo,
  placeholder = 'Escribe un mensaje...',
  textoInicial,
  textoVacio = 'Sin mensajes aún.',
  alturaClase = 'h-72',
  compactoSinMensajes = false,
  autoFocus = false,
}: Props) {
  const [mensajes, setMensajes] = useState<MensajeConversacion[]>([])
  const [texto, setTexto] = useState('')
  const [cargando, setCargando] = useState(true)
  const [enviando, setEnviando] = useState(false)
  const [error, setError] = useState('')
  const [hayMasAntiguos, setHayMasAntiguos] = useState(false)
  const [cargandoAntiguos, setCargandoAntiguos] = useState(false)
  const listaRef = useRef<HTMLDivElement>(null)
  const pegadoAlFinalRef = useRef(true)
  const paginaAntiguaSiguienteRef = useRef(1)
  const primeraCargaRef = useRef(true)
  const textoInicialRef = useRef(textoInicial)
  useEffect(() => { textoInicialRef.current = textoInicial })
  // Las funciones de carga cambian de identidad en cada render del padre; se guardan en un ref
  // para que el polling no se reinicie todo el tiempo.
  const cargarPaginaRef = useRef(cargarPagina)
  useEffect(() => { cargarPaginaRef.current = cargarPagina })

  useEffect(() => {
    setMensajes([])
    setCargando(true)
    setHayMasAntiguos(false)
    setError('')
    paginaAntiguaSiguienteRef.current = 1
    pegadoAlFinalRef.current = true
    primeraCargaRef.current = true
    setTexto('')
  }, [claveHilo])

  const cargar = useCallback(async () => {
    try {
      const data = await cargarPaginaRef.current(0)
      setMensajes(prev => fusionar(prev, data.mensajes))
      if (paginaAntiguaSiguienteRef.current === 1) setHayMasAntiguos(data.hayMasAntiguos)
      // Solo en la primera carga del hilo: si está vacío, deja escrito el mensaje sugerido
      // (sin pisar lo que el usuario ya haya empezado a escribir).
      if (primeraCargaRef.current) {
        primeraCargaRef.current = false
        const sugerido = textoInicialRef.current
        if (sugerido && data.mensajes.length === 0) setTexto(prev => prev || sugerido)
      }
    } catch { /* silencioso: el polling reintenta */ } finally {
      setCargando(false)
    }
  }, [])

  useEffect(() => {
    cargar()
    const id = setInterval(cargar, INTERVALO_MS)
    return () => clearInterval(id)
  }, [cargar, claveHilo])

  useEffect(() => {
    if (!pegadoAlFinalRef.current) return
    listaRef.current?.scrollTo({ top: listaRef.current.scrollHeight })
  }, [mensajes])

  function handleScroll() {
    const el = listaRef.current
    if (!el) return
    pegadoAlFinalRef.current = el.scrollHeight - el.scrollTop - el.clientHeight < 60
  }

  async function cargarAntiguos() {
    if (cargandoAntiguos || !hayMasAntiguos) return
    setCargandoAntiguos(true)
    const el = listaRef.current
    const alturaAntes = el?.scrollHeight ?? 0
    try {
      const data = await cargarPaginaRef.current(paginaAntiguaSiguienteRef.current)
      setMensajes(prev => fusionar(prev, data.mensajes))
      setHayMasAntiguos(data.hayMasAntiguos)
      paginaAntiguaSiguienteRef.current += 1
      requestAnimationFrame(() => {
        if (el) el.scrollTop += el.scrollHeight - alturaAntes
      })
    } catch { /* silencioso */ } finally {
      setCargandoAntiguos(false)
    }
  }

  async function handleEnviar(e: React.FormEvent) {
    e.preventDefault()
    const contenido = texto.trim()
    if (!contenido) return
    setEnviando(true)
    setError('')
    try {
      await enviar(contenido)
      setTexto('')
      pegadoAlFinalRef.current = true
      await cargar()
    } catch (err: unknown) {
      const msg = (err as { response?: { data?: { error?: string } } })?.response?.data?.error
      setError(msg || 'No se pudo enviar el mensaje. Intenta de nuevo.')
    } finally {
      setEnviando(false)
    }
  }

  const compacto = compactoSinMensajes && mensajes.length === 0

  return (
    <div className="flex flex-col rounded-2xl overflow-hidden border border-gray-200 bg-white">
      <div
        ref={listaRef}
        onScroll={handleScroll}
        className={`${compacto ? '' : alturaClase} overflow-y-auto bg-gray-50 ${compacto ? 'px-3 py-2' : 'p-3'} flex flex-col gap-2`}
      >
        {cargando ? (
          <p className={`text-center text-sm text-gray-400 ${compacto ? '' : 'py-4'}`}>Cargando...</p>
        ) : mensajes.length === 0 ? (
          <p className={`text-center text-sm text-gray-400 ${compacto ? '' : 'py-4 my-auto'}`}>{textoVacio}</p>
        ) : (
          <>
            {hayMasAntiguos && (
              <div className="flex justify-center pb-1">
                <button
                  type="button"
                  onClick={cargarAntiguos}
                  disabled={cargandoAntiguos}
                  className="text-xs text-primary-700 hover:underline disabled:opacity-50"
                >
                  {cargandoAntiguos ? 'Cargando...' : 'Cargar mensajes anteriores'}
                </button>
              </div>
            )}
            {mensajes.map(m => (
              <div key={m.id} className={`flex ${m.propio ? 'justify-end' : 'justify-start'}`}>
                <div
                  className={`max-w-[80%] rounded-2xl px-3 py-2 text-sm ${
                    m.propio ? 'bg-primary-600 text-white' : 'bg-white border border-gray-200 text-gray-800'
                  }`}
                >
                  {!m.propio && <p className="text-xs font-medium text-primary-700 mb-0.5">{m.autorUsername}</p>}
                  <p className="whitespace-pre-wrap break-words">{m.contenido}</p>
                  <p className={`text-[10px] mt-1 flex items-center gap-1 ${m.propio ? 'text-white/70 justify-end' : 'text-gray-400'}`}>
                    {new Date(m.fechaEnvio).toLocaleString('es-CO', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })}
                    {m.propio && <span>{m.leido ? '✓✓ Visto' : '✓ Enviado'}</span>}
                  </p>
                </div>
              </div>
            ))}
          </>
        )}
      </div>
      {error && <p className="text-xs text-red-600 px-3 pt-2 bg-white">{error}</p>}
      <form onSubmit={handleEnviar} className="flex gap-2 p-2 border-t border-gray-200 bg-white">
        <input
          value={texto}
          onChange={e => setTexto(e.target.value)}
          placeholder={placeholder}
          maxLength={1000}
          autoFocus={autoFocus}
          className="input flex-1 text-sm"
        />
        <button type="submit" disabled={enviando || !texto.trim()} className="btn-primary text-sm px-4">
          {enviando ? '...' : 'Enviar'}
        </button>
      </form>
    </div>
  )
}
