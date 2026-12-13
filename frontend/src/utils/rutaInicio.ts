// Primera vista tras iniciar sesión o registrarse.
// Quien usa el marketplace (cliente, vendedor) entra al home; quien lo opera
// (admin, moderador) entra directo a su panel.
export function rutaInicioPorRol(role: string): string {
  if (role === 'ADMIN') return '/admin/dashboard'
  if (role === 'MODERADOR') return '/moderador/dashboard'
  return '/'
}
