const ANCHO = 720;
const ALTO = 900;

/**
 * Recorta al centro en 4:5 y reduce la foto antes de enviarla: en el celular pasa de varios MB a
 * unos 150 KB. Es una comodidad; el servidor vuelve a validar y a rehacer la imagen (V2-DA-180).
 * @throws Error si el navegador no puede leer el archivo como imagen
 */
export async function recortarFoto(archivo: Blob): Promise<Blob> {
  const imagen = await createImageBitmap(archivo, { imageOrientation: 'from-image' });
  try {
    const ancho = Math.min(imagen.width, (imagen.height * ANCHO) / ALTO);
    const alto = (ancho * ALTO) / ANCHO;
    const escala = Math.min(1, ANCHO / ancho);
    const lienzo = document.createElement('canvas');
    lienzo.width = Math.round(ancho * escala);
    lienzo.height = Math.round(alto * escala);
    const pincel = lienzo.getContext('2d');
    if (!pincel) throw new Error('Lienzo no disponible');
    // JPEG no tiene transparencia: un recorte sin fondo quedaría negro.
    pincel.fillStyle = 'white';
    pincel.fillRect(0, 0, lienzo.width, lienzo.height);
    pincel.drawImage(
      imagen,
      (imagen.width - ancho) / 2,
      (imagen.height - alto) / 2,
      ancho,
      alto,
      0,
      0,
      lienzo.width,
      lienzo.height,
    );
    return await new Promise<Blob>((listo, fallo) =>
      lienzo.toBlob(
        (blob) => (blob ? listo(blob) : fallo(new Error('No se pudo preparar la foto'))),
        'image/jpeg',
        0.9,
      ),
    );
  } finally {
    imagen.close();
  }
}
