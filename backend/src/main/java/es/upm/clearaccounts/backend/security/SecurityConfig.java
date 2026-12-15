package es.upm.clearaccounts.backend.security;

import java.io.IOException;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import es.upm.clearaccounts.backend.auth.JwtService;
import es.upm.clearaccounts.backend.common.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Configuración de Spring Security: qué rutas son públicas, cómo se valida el JWT de
 * cada petición y con qué se hashean las contraseñas.
 *
 * <p>Está aparte del paquete {@code auth} porque es configuración de Spring, no reglas
 * de negocio. El login no pasa por aquí: lo comprueba {@code AuthService} con el
 * {@link PasswordEncoder}.</p>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Cadena de filtros: rutas públicas, el resto con JWT, sin sesión ni CSRF, y errores
     * 401/403 en el JSON del contrato.
     *
     * @param http       constructor de la configuración que ofrece Spring.
     * @param jsonMapper el mismo conversor a JSON que usan los controladores.
     * @return la cadena de filtros.
     * @throws Exception si Spring no puede construirla.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper jsonMapper) throws Exception {
        // Los errores de los filtros no llegan a GlobalExceptionHandler (ocurren antes de
        // los controladores), así que se escriben aquí.
        AuthenticationEntryPoint unauthorized = (request, response, ex) ->
                writeError(response, jsonMapper, HttpStatus.UNAUTHORIZED, ErrorResponse.UNAUTHORIZED);
        AccessDeniedHandler forbidden = (request, response, ex) ->
                writeError(response, jsonMapper, HttpStatus.FORBIDDEN,
                        new ErrorResponse("FORBIDDEN", "No tienes permiso para hacer esto"));
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                // La primera regla que coincide manda.
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register",
                                "/api/auth/register/**", "/api/auth/login").permitAll()
                        // Imágenes públicas (iconos de categoría y archivos subidos con UUID).
                        .requestMatchers(HttpMethod.GET, "/images/**").permitAll()
                        // Swagger: solo lectura. Con SWAGGER_ENABLED=false estas rutas dan 404.
                        .requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll()
                        // /error: adonde Spring reenvía internamente los errores.
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden))
                // Lee "Authorization: Bearer <jwt>" y lo valida con el JwtDecoder de abajo. Se
                // repite el entry point para que un token caducado o manipulado dé el mismo 401.
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden));
        return http.build();
    }

    /**
     * BCrypt para las contraseñas y los códigos de verificación de toda la aplicación.
     *
     * @return el codificador.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Verificador de los JWT, con la misma clave con la que firma {@link JwtService}.
     *
     * <p>Exige firma HS256 con nuestra clave (rechaza {@code alg: none} y otras claves) y,
     * además, que los datos tengan sentido, porque una firma correcta solo dice quién lo
     * firmó:</p>
     * <ul>
     *   <li>{@code iss} = {@link JwtService#ISSUER};</li>
     *   <li>{@code exp} presente y no pasado (Spring, por defecto, solo lo mira si viene,
     *       y un token sin {@code exp} valdría para siempre);</li>
     *   <li>{@code sub} presente y numérico, para que {@code CurrentUser.id} no falle.</li>
     * </ul>
     * <p>Si algo falla, la petición acaba en el 401 de {@link #securityFilterChain}.</p>
     *
     * @param jwtService servicio que tiene la clave.
     * @return el verificador.
     */
    @Bean
    public JwtDecoder jwtDecoder(JwtService jwtService) {
        OAuth2TokenValidator<Jwt> defaultsWithIssuer = JwtValidators.createDefaultWithIssuer(JwtService.ISSUER);
        OAuth2TokenValidator<Jwt> expRequired = new JwtClaimValidator<Object>(JwtClaimNames.EXP,
                exp -> exp != null);
        // Hasta 18 cifras: siempre cabe en un long.
        OAuth2TokenValidator<Jwt> numericSub = new JwtClaimValidator<String>(JwtClaimNames.SUB,
                sub -> sub != null && sub.matches("^\\d{1,18}$"));
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtService.secretKey())
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // setJwtValidator sustituye a los validadores por defecto: por eso se incluyen arriba.
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                List.of(defaultsWithIssuer, expRequired, numericSub)));
        return decoder;
    }

    private static void writeError(HttpServletResponse response, JsonMapper jsonMapper, HttpStatus status,
            ErrorResponse body) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        // UTF-8 explícito: los mensajes llevan tildes.
        response.setCharacterEncoding("UTF-8");
        jsonMapper.writeValue(response.getWriter(), body);
    }

}
