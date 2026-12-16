package es.upm.clearaccounts.backend.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * Datos generales del documento OpenAPI que genera springdoc ({@code /v3/api-docs} y
 * {@code /swagger-ui.html}): título, descripción y el esquema {@code bearerAuth} del
 * botón «Authorize».
 *
 * <p>Todas las rutas se documentan como protegidas; las públicas lo anulan con
 * {@code @SecurityRequirements} vacío en su controlador. Solo afecta a la documentación:
 * quien protege de verdad las rutas es {@code SecurityConfig}.</p>
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    /**
     * Documento OpenAPI base; springdoc le añade las rutas de los controladores.
     *
     * @return el documento.
     */
    @Bean
    public OpenAPI clearAccountsOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("ClearAccounts API")
                        .version("0.0.1")
                        .description("Backend de ClearAccounts. Cómo probarla paso a paso: "
                                + "[docs/backend-guia.md §6](https://github.com/dechrysler/ClearAccounts/blob/main/docs/backend-guia.md). "
                                + "El contrato es docs/modelo-datos-y-api.md: si no coincide con esta página, manda el contrato."))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }

}
