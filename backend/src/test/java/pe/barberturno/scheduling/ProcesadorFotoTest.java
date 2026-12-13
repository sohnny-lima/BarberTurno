package pe.barberturno.scheduling;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.support.FotosPrueba;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V2-DA-180: la imagen recibida se valida y se rehace antes de guardarla. */
class ProcesadorFotoTest {
    private final ProcesadorFoto procesador = new ProcesadorFoto();

    @ParameterizedTest
    @CsvSource({"320,400,320,400", "1600,900,720,900", "900,1600,720,900", "2400,2400,720,900", "400,400,320,400"})
    void procesar_jpegValido_recortaCuatroQuintosSinAmpliar(int ancho, int alto, int anchoFinal, int altoFinal) throws Exception {
        var foto = procesador.procesar(FotosPrueba.imagen(ancho, alto, Color.ORANGE, "jpg"));
        var resultado = leer(foto.contenido());
        assertThat(resultado.getWidth()).isEqualTo(anchoFinal);
        assertThat(resultado.getHeight()).isEqualTo(altoFinal);
        assertThat(foto.version()).matches("[0-9a-f]{16}");
    }

    @Test void procesar_recortaElCentro() throws Exception {
        var origen = new BufferedImage(1200, 500, BufferedImage.TYPE_INT_RGB);
        var pincel = origen.createGraphics();
        pincel.setColor(Color.RED); pincel.fillRect(0, 0, 1200, 500);
        pincel.setColor(Color.BLUE); pincel.fillRect(400, 0, 400, 500);
        pincel.dispose();
        var salida = new java.io.ByteArrayOutputStream();
        ImageIO.write(origen, "jpg", salida);
        var resultado = leer(procesador.procesar(salida.toByteArray()).contenido());
        for (int x : new int[] {3, resultado.getWidth() / 2, resultado.getWidth() - 4}) {
            var color = new Color(resultado.getRGB(x, 250));
            assertThat(color.getBlue()).isGreaterThan(200);
            assertThat(color.getRed()).isLessThan(60);
        }
    }

    @Test void procesar_quitaMetadatos_yLaVersionDependeSoloDeLaImagen() {
        byte[] limpia = FotosPrueba.imagen(800, 1000, Color.GREEN, "jpg");
        var conUbicacion = procesador.procesar(FotosPrueba.conExif(limpia, "GPS -13.16 -74.22"));
        assertThat(new String(conUbicacion.contenido(), StandardCharsets.ISO_8859_1)).doesNotContain("Exif", "GPS");
        assertThat(conUbicacion.version()).isEqualTo(procesador.procesar(limpia).version());
        assertThat(conUbicacion.version())
                .isNotEqualTo(procesador.procesar(FotosPrueba.imagen(800, 1000, Color.PINK, "jpg")).version());
    }

    @Test void procesar_imagenDificilDeComprimir_noSuperaElMaximoGuardado() {
        assertThat(procesador.procesar(FotosPrueba.ruido(1000, 1250)).contenido().length)
                .isLessThanOrEqualTo(ProcesadorFoto.MAXIMO_GUARDADO);
    }

    @Test void procesar_progresivoYCmyk_salenComoJpegRgbNormal() throws Exception {
        for (byte[] recibido : new byte[][] {FotosPrueba.progresivo(1600, 2000), FotosPrueba.cmyk(1600, 2000)}) {
            var resultado = leer(procesador.procesar(recibido).contenido());
            assertThat(resultado.getWidth()).isEqualTo(720);
            assertThat(resultado.getRaster().getNumBands()).isEqualTo(3);
        }
    }

    @ParameterizedTest @CsvSource({"319,400", "320,399", "2401,800", "800,2401"})
    void procesar_medidasFueraDeLimite_rechaza(int ancho, int alto) {
        rechaza(FotosPrueba.imagen(ancho, alto, Color.ORANGE, "jpg"));
    }

    @Test void procesar_loQueNoEsUnJpegCompleto_rechaza() {
        byte[] jpeg = FotosPrueba.ruido(400, 500);
        rechaza(new byte[0]);
        rechaza("<script>alert(1)</script>".getBytes(StandardCharsets.US_ASCII));
        rechaza(FotosPrueba.imagen(800, 1000, Color.ORANGE, "png"));
        rechaza(Arrays.copyOf(jpeg, 200));
        rechaza(Arrays.copyOf(jpeg, jpeg.length / 2));
        rechaza(new byte[ProcesadorFoto.MAXIMO_RECIBIDO + 1]);
    }

    private void rechaza(byte[] recibido) {
        assertThatThrownBy(() -> procesador.procesar(recibido)).isInstanceOfSatisfying(NegocioException.class,
                error -> assertThat(error.codigo()).isEqualTo(ErrorCodigo.VALIDACION));
    }

    private static BufferedImage leer(byte[] jpeg) throws Exception { return ImageIO.read(new ByteArrayInputStream(jpeg)); }
}
