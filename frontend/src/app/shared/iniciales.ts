/** Hasta dos iniciales en mayúsculas para representar a una persona sin foto. */
export function iniciales(nombre: string): string {
  return nombre
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((parte) => Array.from(parte)[0] ?? '')
    .join('')
    .toUpperCase();
}
