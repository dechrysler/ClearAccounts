package es.upm.clearaccounts.backend.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envío de correos del backend. Hoy solo manda el código de verificación del registro.
 *
 * <p>Existe para aislar el correo del resto de la lógica: {@code AuthService} solo llama a
 * {@link #sendVerificationCode(String, String)} y no sabe si por debajo hay Mailpit (en
 * desarrollo) o un servidor SMTP real (en el servidor).</p>
 *
 * <p>En desarrollo, Mailpit recibe los correos y los muestra en
 * <a href="http://localhost:8025">http://localhost:8025</a> sin enviarlos a Internet.</p>
 */
// @Service: componente de la capa de servicio, detectado por Spring al arrancar.
@Service
public class EmailService {

    /** Cliente de Spring para enviar correo (configurado en application.yml → spring.mail). */
    private final JavaMailSender mailSender;

    /** Remitente que aparecerá en el correo (app.mail.from en application.yml). */
    private final String from;

    /**
     * Inyecta el cliente de correo y lee el remitente de la configuración.
     *
     * @param mailSender cliente SMTP que crea Spring Boot con spring.mail.*.
     * @param from       remitente por defecto.
     */
    // @Value lee una propiedad de application.yml (o variable de entorno) y la pasa como
    // argumento al constructor. "${app.mail.from}" es la clave; si no existe, el arranque falla.
    public EmailService(JavaMailSender mailSender, @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    /**
     * Envía el código de verificación al correo indicado.
     *
     * <p>Si el envío falla, la excepción sube tal cual: el servicio de registro deshace la
     * transacción (no deja un registro pendiente con un código que nadie ha recibido) y el
     * cliente recibe un 500.</p>
     *
     * <p>Importante: el código se envía por correo, **nunca** se escribe en los logs.</p>
     *
     * @param to   correo destinatario, ya normalizado.
     * @param code código de 6 dígitos.
     */
    public void sendVerificationCode(String to, String code) {
        // SimpleMailMessage es un correo de texto plano, suficiente para este proyecto.
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject("Tu código de ClearAccounts");
        // El cuerpo va en español y explica qué hacer y cuánto dura el código.
        message.setText("""
                Hola:

                Tu código de verificación de ClearAccounts es: %s

                El código caduca en 5 minutos. Si no has creado una cuenta, puedes ignorar este correo.

                — ClearAccounts
                """.formatted(code));
        // send() entrega el mensaje al servidor SMTP configurado.
        mailSender.send(message);
    }

}
