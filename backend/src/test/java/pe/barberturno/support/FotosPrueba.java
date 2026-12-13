package pe.barberturno.support;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.Raster;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;

/** Imágenes sintéticas para las pruebas de fotos; nunca retratan a personas. */
public final class FotosPrueba {
    private FotosPrueba() { }

    /** Degradado del tono pedido, en el formato indicado (jpg o png). */
    public static byte[] imagen(int ancho, int alto, Color tono, String formato) {
        var imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        var pincel = imagen.createGraphics();
        pincel.setPaint(new GradientPaint(0, 0, tono, ancho, alto, Color.BLACK));
        pincel.fillRect(0, 0, ancho, alto);
        pincel.dispose();
        return codificar(imagen, formato);
    }

    /** JPEG de ruido, el peor caso para la compresión. */
    public static byte[] ruido(int ancho, int alto) {
        var azar = new Random(7);
        var imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < alto; y++) for (int x = 0; x < ancho; x++) imagen.setRGB(x, y, azar.nextInt(1 << 24));
        return codificar(imagen, "jpg");
    }

    /** JPEG progresivo, el que más memoria exige al abrirse. */
    public static byte[] progresivo(int ancho, int alto) {
        var parametros = ImageIO.getImageWritersByFormatName("jpeg").next().getDefaultWriteParam();
        parametros.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
        return escribir(new IIOImage(new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB), null, null), parametros);
    }

    /** JPEG CMYK con la marca Adobe (APP14), como los de imprenta. */
    public static byte[] cmyk(int ancho, int alto) {
        var canales = Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, ancho, alto, 4, null);
        byte[] jpeg = escribir(new IIOImage(canales, null, null), null);
        byte[] adobe = {(byte) 0xFF, (byte) 0xEE, 0, 14, 'A', 'd', 'o', 'b', 'e', 0, 100, 0, 0, 0, 0, 0};
        var salida = new ByteArrayOutputStream();
        salida.write(jpeg, 0, 2);
        salida.writeBytes(adobe);
        salida.write(jpeg, 2, jpeg.length - 2);
        return salida.toByteArray();
    }

    private static byte[] escribir(IIOImage imagen, ImageWriteParam parametros) {
        var escritor = ImageIO.getImageWritersByFormatName("jpeg").next();
        var salida = new ByteArrayOutputStream();
        try (var flujo = ImageIO.createImageOutputStream(salida)) {
            escritor.setOutput(flujo);
            escritor.write(null, imagen, parametros);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            escritor.dispose();
        }
        return salida.toByteArray();
    }

    /** Inserta un segmento EXIF (APP1) con el texto dado justo después del inicio del JPEG. */
    public static byte[] conExif(byte[] jpeg, String texto) {
        byte[] datos = ("Exif\0\0" + texto).getBytes(StandardCharsets.US_ASCII);
        var salida = new ByteArrayOutputStream();
        salida.write(jpeg, 0, 2);
        salida.write(0xFF); salida.write(0xE1);
        salida.write((datos.length + 2) >> 8); salida.write((datos.length + 2) & 0xFF);
        salida.writeBytes(datos);
        salida.write(jpeg, 2, jpeg.length - 2);
        return salida.toByteArray();
    }

    private static byte[] codificar(BufferedImage imagen, String formato) {
        var salida = new ByteArrayOutputStream();
        try { ImageIO.write(imagen, formato, salida); } catch (IOException e) { throw new IllegalStateException(e); }
        return salida.toByteArray();
    }
}
