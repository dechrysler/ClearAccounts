package es.upm.clearaccounts.backend.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envía los correos del backend (hoy, solo el código de verificación). Aísla el correo
 * del resto: {@code AuthService} no sabe si detrás hay Mailpit (en local) o un SMTP real.
 */
@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final String from;

    public EmailService(JavaMailSender mailSender, @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    /**
     * Envía el código de verificación. Si el envío falla, la excepción sube tal cual para
     * que el registro deshaga su transacción (no queda un código que nadie ha recibido). El
     * código nunca se escribe en los logs.
     *
     * @param to           correo destinatario.
     * @param code         código de 6 dígitos.
     * @param validMinutes minutos que vale el código (se dice en el correo).
     */
    public void sendVerificationCode(String to, String code, int validMinutes) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject("Tu código de ClearAccounts");
        message.setText("""
                Hola:

                Tu código de verificación de ClearAccounts es: %s

                El código caduca en %d minutos. Si no has creado una cuenta, puedes ignorar este correo.

                — ClearAccounts
                """.formatted(code, validMinutes));
        mailSender.send(message);
    }

}
