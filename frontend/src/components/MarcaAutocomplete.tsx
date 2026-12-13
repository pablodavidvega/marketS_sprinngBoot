import { useState } from 'react'

// Opción fija para productos sin marca (genéricos, artesanales, usados sin marca visible).
// El backend la reconoce y guarda el producto con marca nula: no se crea como marca.
export const SIN_MARCA = 'Sin marca'

export function esSinMarca(valor: string) {
  const v = valor.trim().toLowerCase()
  return v === 'sin marca' || v === 'ninguna' || v === 'ninguno'
}

// ─── Input de marca: texto libre con autocompletado de marcas existentes ───
// Si lo escrito no coincide (sin distinguir mayúsculas) con ninguna marca ya
// creada, el backend la crea al vuelo al guardar el producto.
export default function MarcaAutocomplete({ value, marcas, onChange }: {
  value: string
  marcas: { id: number; nombre: string }[]
  onChange: (v: string) => void
}) {
  const [abierto, setAbierto] = useState(false)
  const texto = value.trim().toLowerCase()
  const marcasReales = marcas.filter(m => !esSinMarca(m.nombre))
  const sugerencias = (texto ? marcasReales.filter(m => m.nombre.toLowerCase().includes(texto)) : marcasReales).slice(0, 8)
  const existeExacta = marcasReales.some(m => m.nombre.toLowerCase() === texto)
  const sinMarca = esSinMarca(value)
  const mostrarSinMarca = !texto || SIN_MARCA.toLowerCase().includes(texto)

  return (
    <div className="relative">
      <input
        className="input"
        value={value}
        onChange={e => onChange(e.target.value)}
        onFocus={() => setAbierto(true)}
        onBlur={() => setTimeout(() => setAbierto(false), 150)}
        placeholder="Ej: Nike, Adidas... o Sin marca"
        autoComplete="off"
      />
      {abierto && (mostrarSinMarca || sugerencias.length > 0) && (
        <ul className="absolute z-20 mt-1 w-full max-h-40 overflow-y-auto bg-white border border-gray-200 rounded-lg shadow-lg text-sm">
          {mostrarSinMarca && (
            <li
              className="px-3 py-1.5 cursor-pointer hover:bg-gray-50 italic text-gray-500 border-b border-gray-100"
              onMouseDown={() => { onChange(SIN_MARCA); setAbierto(false) }}
            >
              {SIN_MARCA}
            </li>
          )}
          {sugerencias.map(m => (
            <li
              key={m.id}
              className="px-3 py-1.5 cursor-pointer hover:bg-gray-50"
              onMouseDown={() => { onChange(m.nombre); setAbierto(false) }}
            >
              {m.nombre}
            </li>
          ))}
        </ul>
      )}
      {value.trim() && !sinMarca && !existeExacta && (
        <p className="text-[11px] text-gray-400 mt-1">Se creará "{value.trim()}" como marca nueva</p>
      )}
    </div>
  )
}
