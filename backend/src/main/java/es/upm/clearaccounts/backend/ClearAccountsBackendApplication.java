package es.upm.clearaccounts.backend;

import java.util.List;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Punto de entrada del backend: arranca Spring Boot, que crea y conecta todas las piezas
 * (controladores, servicios, repositorios, conexión a PostgreSQL…). Antes comprueba que
 * existen los secretos obligatorios ({@link RequiredSecretsCheck}).
 */
@SpringBootApplication
public class ClearAccountsBackendApplication {

    /**
     * Arranca el servidor y lo deja escuchando hasta que se para con Ctrl+C.
     *
     * @param args argumentos de la línea de comandos.
     */
    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(ClearAccountsBackendApplication.class);
        app.addListeners(new RequiredSecretsCheck());
        app.run(args);
    }

    /**
     * Para el arranque con un mensaje claro si falta {@code DB_PASSWORD} o
     * {@code JWT_SECRET}.
     *
     * <p>Los secretos no tienen valor por defecto (el repositorio es público) y, si faltan,
     * Spring no siempre se queja con claridad: con la contraseña de la base de datos daría
     * un confuso «password authentication failed». Se ejecuta cuando Spring ya ha leído
     * {@code application.yml}, {@code .env} y las variables de entorno, pero aún no ha
     * creado nada.</p>
     */
    static class RequiredSecretsCheck implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

        private static final List<String> REQUIRED = List.of("DB_PASSWORD", "JWT_SECRET");

        /**
         * Lanza una excepción con las variables que faltan (o están vacías).
         *
         * @param event evento con la configuración ya leída.
         */
        @Override
        public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
            Environment env = event.getEnvironment();
            List<String> missing = REQUIRED.stream()
                    .filter(name -> !StringUtils.hasText(env.getProperty(name)))
                    .toList();
            if (!missing.isEmpty()) {
                throw new IllegalStateException("Faltan variables obligatorias: " + missing
                        + ". En local: copia backend/.env.example a backend/.env, rellénalas y arranca"
                        + " desde la carpeta backend/. En el servidor: defínelas como variables de entorno.");
            }
        }

    }

}
