import api from './axios'
import type { Encuentro } from '../types'

// Encuentro para la entrega dentro de una conversación por producto (uno por conversación).
export const getEncuentro = (conversacionId: number) =>
  api.get<Partial<Encuentro>>(`/api/conversaciones/${conversacionId}/encuentro`)

export const guardarEncuentro = (
  conversacionId: number,
  data: { lugar: string; fechaHora: string; nota?: string }
) => api.put<Encuentro>(`/api/conversaciones/${conversacionId}/encuentro`, data)

export const cancelarEncuentro = (conversacionId: number) =>
  api.delete(`/api/conversaciones/${conversacionId}/encuentro`)

export const confirmarEncuentro = (conversacionId: number) =>
  api.post<Encuentro>(`/api/conversaciones/${conversacionId}/encuentro/confirmar`)
