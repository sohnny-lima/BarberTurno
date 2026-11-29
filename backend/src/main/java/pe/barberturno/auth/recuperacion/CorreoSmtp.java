package pe.barberturno.auth.recuperacion;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Envía enlaces de recuperación como texto plano mediante el SMTP configurado.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public class CorreoSmtp implements EnvioCorreo {
    private final JavaMailSender remitente;
    private final String direccionRemitente;

    /**
     * Prepara el adaptador SMTP con el remitente verificado de la aplicación.
     * @param remitente cliente SMTP autoconfigurado por Spring Boot
     * @param direccionRemitente dirección de origen configurada, no nula
     */
    public CorreoSmtp(JavaMailSender remitente, String direccionRemitente) {
        this.remitente = remitente;
        this.direccionRemitente = direccionRemitente;
    }

    /**
     * Entrega un correo de texto plano sin registrar sus datos.
     * @param destinatario dirección de la cuenta activa
     * @param asunto asunto del mensaje
     * @param texto texto plano que incluye el enlace de recuperación
     */
    @Override
    public void enviar(String destinatario, String asunto, String texto) {
        var mensaje = new SimpleMailMessage();
        mensaje.setFrom(direccionRemitente);
        mensaje.setTo(destinatario);
        mensaje.setSubject(asunto);
        mensaje.setText(texto);
        remitente.send(mensaje);
    }
}
