const PATRON_SLUG = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

/**
 * Comprueba si una cadena tiene el formato canónico de nombre corto de una barbería
 * (letras minúsculas y dígitos separados por guiones simples).
 *
 * @param slug - Cadena que se desea validar como nombre corto.
 * @returns `true` si cumple el formato de nombre corto; `false` en caso contrario.
 */
export function esSlug(slug: string): boolean {
  return PATRON_SLUG.test(slug);
}

/**
 * Extrae el nombre corto de una barbería a partir de un identificador directo o de un enlace HTTPS
 * con la forma `/n/{slug}`.
 *
 * @param entrada - Texto escrito o pegado por la persona (nombre corto o URL completa).
 * @returns El nombre corto válido o `null` si la entrada no contiene uno reconocible.
 */
export function slugDesdeTexto(entrada: string): string | null {
  const texto = entrada.trim();
  if (esSlug(texto)) return texto;
  try {
    const url = new URL(texto);
    if (url.protocol !== 'https:') return null;
    const segmentos = url.pathname.split('/').filter(Boolean);
    const slug = segmentos[0] === 'n' ? segmentos[1] : null;
    return slug && esSlug(slug) ? slug : null;
  } catch {
    return null;
  }
}
