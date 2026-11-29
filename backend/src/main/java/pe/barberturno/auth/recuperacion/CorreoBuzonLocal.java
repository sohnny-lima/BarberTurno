package pe.barberturno.auth.recuperacion;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/**
 * Escribe mensajes de prueba en archivos de texto de un directorio local.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public class CorreoBuzonLocal implements EnvioCorreo {
    private final Path directorio;

    /**
     * Configura el directorio aislado del buzón de desarrollo o E2E.
     * @param directorio ruta local ya validada como configuración no vacía
     */
    public CorreoBuzonLocal(Path directorio) {
        this.directorio = directorio;
    }

    /**
     * Persiste un mensaje completo para inspección local, sin HTML ni seguimiento.
     * @param destinatario dirección a la que se habría enviado el mensaje
     * @param asunto asunto del correo
     * @param texto contenido de texto plano
     * @throws IllegalStateException si no se puede escribir el mensaje
     */
    @Override
    public void enviar(String destinatario, String asunto, String texto) {
        try {
            Files.createDirectories(directorio);
            Path archivo = directorio.resolve(UUID.randomUUID() + ".txt");
            Files.writeString(archivo, "Para: " + destinatario + "\nAsunto: " + asunto + "\n\n" + texto,
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException excepcion) {
            throw new IllegalStateException("No se pudo escribir el correo en el buzón local.", excepcion);
        }
    }
}
