package pe.barberturno.scheduling;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.springframework.stereotype.Component;
import pe.barberturno.common.error.ManejadorErrores.ErrorCampo;
import pe.barberturno.common.error.NegocioException;

/**
 * Rehace la foto recibida antes de guardarla (V2-DA-180): solo sobreviven los píxeles, sin metadatos
 * como la ubicación, en un JPEG 4:5 de tamaño acotado. No aplica la orientación EXIF porque el
 * navegador ya envía la imagen orientada.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Component
public class ProcesadorFoto {
    /** Tamaño máximo aceptado del archivo recibido, en bytes. */
    public static final int MAXIMO_RECIBIDO = 2 * 1024 * 1024;
    /** Tamaño máximo del resultado; coincide con la restricción {@code barbero_foto_tamano}. */
    static final int MAXIMO_GUARDADO = 300 * 1024;
    static final int ANCHO = 720;
    static final int ALTO = 900;
    private static final int ANCHO_MINIMO = 320;
    private static final int ALTO_MINIMO = 400;
    private static final int LADO_MAXIMO = 2400;
    private static final float[] CALIDADES = {0.85f, 0.75f, 0.6f, 0.45f};

    /** No guarda estado: cada foto se procesa por separado, también en peticiones simultáneas. */
    public ProcesadorFoto() { }

    /**
     * Resultado listo para guardar.
     * @param contenido JPEG RGB sin metadatos, de hasta 300 KB
     * @param version 16 primeros hexadecimales del SHA-256 del contenido; cambia con la imagen
     * @author Sohnny Walter Lima Infanzón
     * @version 1.0
     */
    public record FotoProcesada(byte[] contenido, String version) { }

    /**
     * Valida el archivo y lo convierte en la foto definitiva, recortada al centro.
     * Las medidas se comprueban en la cabecera, antes de reservar memoria para los píxeles, y las fotos
     * se tratan de una en una: un JPEG progresivo ocupa decenas de MB al abrirse y la operación es rara.
     * @param recibido bytes enviados por el navegador; puede exceder el máximo en un byte para detectarlo
     * @return foto 4:5 de hasta 720 × 900 con su versión
     * @throws NegocioException VALIDACION (400) si pesa demasiado, no es un JPEG íntegro o sus medidas
     * quedan fuera de los límites
     */
    public synchronized FotoProcesada procesar(byte[] recibido) {
        if (recibido.length > MAXIMO_RECIBIDO) throw invalida("La foto no puede pesar más de 2 MB.");
        byte[] contenido = codificar(recortar(leer(recibido)));
        return new FotoProcesada(contenido, version(contenido));
    }

    private BufferedImage leer(byte[] recibido) {
        ImageReader lector = ImageIO.getImageReadersByFormatName("jpeg").next();
        try (var entrada = new MemoryCacheImageInputStream(new ByteArrayInputStream(recibido))) {
            var incompleta = new AtomicBoolean();
            lector.setInput(entrada, true, true);
            // Un archivo cortado se decodifica con relleno gris y solo produce una advertencia.
            lector.addIIOReadWarningListener((origen, aviso) -> incompleta.set(true));
            int ancho = lector.getWidth(0);
            int alto = lector.getHeight(0);
            if (ancho < ANCHO_MINIMO || alto < ALTO_MINIMO || ancho > LADO_MAXIMO || alto > LADO_MAXIMO) {
                throw invalida("La foto debe medir al menos 320 × 400 píxeles y como máximo 2400 por lado.");
            }
            var parametros = lector.getDefaultReadParam();
            int salto = Math.max(1, Math.min(ancho / (2 * ANCHO), alto / (2 * ALTO)));
            parametros.setSourceSubsampling(salto, salto, 0, 0);
            BufferedImage imagen = lector.read(0, parametros);
            if (incompleta.get()) throw ilegible();
            return imagen;
        } catch (NegocioException propia) {
            throw propia;
        } catch (IOException | RuntimeException noEsJpeg) {
            throw ilegible();
        } finally {
            lector.dispose();
        }
    }

    private BufferedImage recortar(BufferedImage origen) {
        int ancho = Math.min(origen.getWidth(), origen.getHeight() * ANCHO / ALTO);
        int alto = Math.min(origen.getHeight(), ancho * ALTO / ANCHO);
        int x = (origen.getWidth() - ancho) / 2;
        int y = (origen.getHeight() - alto) / 2;
        double escala = Math.min(1, (double) ANCHO / ancho);
        var destino = new BufferedImage((int) Math.round(ancho * escala), (int) Math.round(alto * escala),
                BufferedImage.TYPE_INT_RGB);
        var pincel = destino.createGraphics();
        try {
            pincel.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            pincel.drawImage(origen, 0, 0, destino.getWidth(), destino.getHeight(),
                    x, y, x + ancho, y + alto, Color.WHITE, null);
        } finally {
            pincel.dispose();
        }
        return destino;
    }

    private byte[] codificar(BufferedImage imagen) {
        for (float calidad : CALIDADES) {
            byte[] resultado = codificar(imagen, calidad);
            if (resultado.length <= MAXIMO_GUARDADO) return resultado;
        }
        throw invalida("No se pudo reducir la foto. Pruebe con otra imagen.");
    }

    private byte[] codificar(BufferedImage imagen, float calidad) {
        var escritor = ImageIO.getImageWritersByFormatName("jpeg").next();
        var bytes = new ByteArrayOutputStream();
        try (var salida = new MemoryCacheImageOutputStream(bytes)) {
            escritor.setOutput(salida);
            var parametros = escritor.getDefaultWriteParam();
            parametros.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parametros.setCompressionQuality(calidad);
            escritor.write(null, new IIOImage(imagen, null, null), parametros);
        } catch (IOException imposible) {
            throw new IllegalStateException("No se pudo codificar la foto en memoria.", imposible);
        } finally {
            escritor.dispose();
        }
        return bytes.toByteArray();
    }

    private static String version(byte[] contenido) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(contenido);
            return HexFormat.of().formatHex(resumen, 0, 8);
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("SHA-256 no está disponible.", imposible);
        }
    }

    private static NegocioException ilegible() {
        return invalida("No se pudo leer la foto. Envíe una imagen JPEG completa.");
    }

    private static NegocioException invalida(String mensaje) {
        return new NegocioException(mensaje, List.of(new ErrorCampo("foto", mensaje)));
    }
}
