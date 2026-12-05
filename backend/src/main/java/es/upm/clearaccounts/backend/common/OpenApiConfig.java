package es.upm.clearaccounts.backend.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * Configuración de la documentación de la API (OpenAPI 3) que genera springdoc.
 *
 * <p><b>¿Qué es OpenAPI y qué es Swagger UI?</b> Son dos cosas distintas:</p>
 * <ul>
 *   <li><b>OpenAPI</b> es un <i>formato</i> (un JSON con una estructura acordada) que
 *       describe una API HTTP: qué rutas hay, qué método, qué JSON recibe y devuelve cada
 *       una, qué códigos de error puede dar y cómo se autentica. Lo consume cualquier
 *       herramienta, no solo un navegador.</li>
 *   <li><b>Swagger UI</b> es una <i>página web</i> que lee ese JSON y lo pinta como una
 *       lista de endpoints con un botón «Try it out» para lanzar peticiones de verdad.</li>
 * </ul>
 *
 * <p><b>¿Qué hace springdoc?</b> Al arrancar, lee los controladores ({@code @RestController},
 * {@code @GetMapping}…), los DTOs y las anotaciones de Swagger ({@code @Operation},
 * {@code @ApiResponse}, {@code @Schema}) y escribe solo el JSON de OpenAPI. Por eso no hay
 * que mantener a mano un archivo de documentación: se actualiza al cambiar el código.</p>
 *
 * <p><b>¿Y el contrato?</b> El contrato del proyecto sigue siendo
 * {@code docs/modelo-datos-y-api.md}. La documentación generada es una ayuda para probar la
 * API; si el JSON de Swagger y ese documento no coinciden, manda el documento y se corrige
 * el código (y, si toca, se actualiza el documento en el mismo cambio).</p>
 *
 * <p><b>¿Qué es un SecurityScheme?</b> Es la forma de contarle a OpenAPI cómo se autentica
 * la API. Aquí se declara un esquema HTTP «bearer» con formato JWT: Swagger UI lo usa para
 * pintar el botón «Authorize», donde se pega el token, y para añadir
 * {@code Authorization: Bearer <token>} a las peticiones de prueba. No cambia nada en el
 * servidor: quien protege de verdad las rutas es {@code SecurityConfig}. Por eso los
 * endpoints públicos llevan {@code @SecurityRequirements} vacío en el controlador: para que
 * Swagger no les pinte el candado.</p>
 */
@Configuration
public class OpenApiConfig {

    /**
     * Nombre interno del esquema de seguridad. Es el mismo que se usa en
     * {@code @SecurityRequirement(name = ...)}; debe coincidir con el del componente.
     */
    public static final String BEARER_SCHEME = "bearerAuth";

    /**
     * Define el documento OpenAPI: título, versión, descripción y cómo autenticarse.
     *
     * <p>springdoc toma este bean y le añade las rutas que descubre en los controladores.</p>
     *
     * @return el documento OpenAPI base de ClearAccounts.
     */
    @Bean
    public OpenAPI clearAccountsOpenAPI() {
        return new OpenAPI()
                // Información que se ve arriba en Swagger UI. La descripción admite Markdown.
                .info(new Info()
                        .title("ClearAccounts API")
                        .version("0.0.1")
                        .description("""
                                API del backend de **ClearAccounts**, la app para registrar gastos
                                personales y dividir gastos en grupos.

                                **Cómo probarla desde esta página**

                                1. `POST /api/auth/register` con nombre, correo y contraseña. Responde
                                   202 y envía un código de 6 dígitos al correo (en local, a Mailpit:
                                   <http://localhost:8025>).
                                2. `POST /api/auth/register/verify` con ese correo y el código. Responde
                                   201 con un **JWT** (el campo `token`) y los datos del usuario.
                                3. Pulsa el botón **Authorize** (arriba a la derecha), pega el token
                                   **sin** la palabra `Bearer` y acepta. Swagger añadirá la cabecera
                                   `Authorization: Bearer <token>` a las peticiones protegidas.
                                4. Prueba `GET /api/me` o `POST /api/auth/logout`.

                                El token es un secreto: no lo compartas ni lo pegues en webs de
                                terceros. Caduca a los 30 días.

                                El contrato de referencia del proyecto es
                                `docs/modelo-datos-y-api.md`; si algo no coincide con esta página,
                                manda el documento.
                                """))
                // Componente de seguridad: HTTP + esquema "bearer" + formato JWT.
                // Es lo que Swagger UI usa para el botón "Authorize".
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Pega aquí el JWT que devuelven /api/auth/login "
                                        + "o /api/auth/register/verify.")))
                // Requisito GLOBAL: por defecto, todos los endpoints se documentan como
                // protegidos (con candado). Los públicos lo desactivan con
                // @SecurityRequirements en el controlador.
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }

}
