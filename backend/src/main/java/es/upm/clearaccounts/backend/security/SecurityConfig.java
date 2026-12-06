package es.upm.clearaccounts.backend.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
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
import org.springframework.security.web.SecurityFilterChain;

import es.upm.clearaccounts.backend.auth.JwtService;
import es.upm.clearaccounts.backend.user.UserRepository;

/**
 * Configuración central de Spring Security: qué rutas son públicas, cómo se valida el JWT
 * y cómo se comprueba la contraseña en el login.
 *
 * <p>Está en el paquete {@code security} (no en {@code auth}) para separar dos cosas:</p>
 * <ul>
 *   <li>{@code auth}: reglas de negocio de las cuentas (registro con código, login, firma
 *       de JWT);</li>
 *   <li>{@code security}: la "fontanería" de Spring Security (cadena de filtros,
 *       adaptadores de {@code UserDetails}, respuestas de error de los filtros).</li>
 * </ul>
 *
 * <p><b>Conceptos que aparecen aquí:</b></p>
 * <ul>
 *   <li><b>Cadena de filtros</b>: antes de llegar a los controladores, cada petición pasa
 *       por una serie de filtros (servlet filters). El {@link SecurityFilterChain} decide
 *       cuáles se aplican y en qué orden. Uno de ellos lee
 *       {@code Authorization: Bearer <jwt>}, lo verifica y, si es válido, rellena el
 *       {@code SecurityContext} con la identidad del usuario.</li>
 *   <li><b>{@code SecurityContext}</b>: "quién ha hecho esta petición". Los controladores
 *       pueden leerlo con {@code @AuthenticationPrincipal}.</li>
 *   <li><b>{@code AuthenticationManager}</b>: el objeto al que se le pasa correo+contraseña
 *       y responde "autenticado" o lanza un error. Lo usa el login.</li>
 *   <li><b>{@code DaoAuthenticationProvider}</b>: la pieza que, dentro del manager, carga el
 *       usuario con el {@code UserDetailsService} y compara la contraseña con BCrypt.</li>
 * </ul>
 */
@Configuration
// @EnableWebSecurity activa la seguridad web de Spring Security (crea la cadena de filtros
// a partir del bean SecurityFilterChain de abajo).
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Define la cadena de filtros: rutas públicas, rutas protegidas y respuestas de error.
     *
     * @param http constructor de la seguridad HTTP que ofrece Spring.
     * @return la cadena de filtros que usará el servidor.
     * @throws Exception si Spring no puede construir la configuración.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        // Se crean aquí (no son beans) para que este archivo sea la única fuente de la
        // configuración de seguridad y no dependa de escaneos de componentes.
        RestAuthenticationEntryPoint entryPoint = new RestAuthenticationEntryPoint();
        RestAccessDeniedHandler deniedHandler = new RestAccessDeniedHandler();
        http
                // CSRF (Cross-Site Request Forgery) protege formularios que usan cookies de
                // sesión: un navegador manda la cookie automáticamente y otra web podría
                // aprovecharlo. Nuestra API no usa cookies (el token va en una cabecera que
                // pone la app), así que no hay nada que falsificar y se desactiva.
                .csrf(csrf -> csrf.disable())
                // STATELESS: el servidor no guarda sesión entre peticiones. Cada petición se
                // autentica sola con su JWT; no hay HttpSession ni tabla sessions. Es lo que
                // permite escalar y lo que hace que el token caduque por su propio exp.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Desactivamos el login con ventana del navegador (Basic) y el formulario de
                // login: nuestra API solo entiende JSON.
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                // Reglas de acceso por ruta. El orden importa: la primera que coincide manda.
                .authorizeHttpRequests(requests -> requests
                        // Públicas: health, registro (y sus subrutas verify/resend), login y
                        // /error (a donde Spring redirige internamente los errores).
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register",
                                "/api/auth/register/**", "/api/auth/login").permitAll()
                        // Documentación de la API: el JSON de OpenAPI (/v3/api-docs) y la
                        // Swagger UI (/swagger-ui.html y /swagger-ui/**) son documentación
                        // pública y se leen sin token. Solo GET: no se abre nada más y, si
                        // en el servidor se apaga Swagger con SWAGGER_ENABLED=false, estas
                        // rutas dejan de existir y responden 404.
                        .requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Todo lo demás exige un JWT válido.
                        .anyRequest().authenticated())
                // Respuestas de error de los filtros (no llegan al @RestControllerAdvice).
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler))
                // Activa la validación de "Authorization: Bearer <jwt>" con el JwtDecoder.
                // Al poner el mismo entryPoint también aquí, un token caducado o manipulado
                // responde el mismo 401 en JSON.
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler));
        return http.build();
    }

    /**
     * Codificador de contraseñas de toda la aplicación.
     *
     * <p>BCrypt es lento a propósito (frena la fuerza bruta) y añade una sal aleatoria a
     * cada hash, de modo que dos contraseñas iguales dan hashes distintos. No es cifrado: es
     * un hash de un solo sentido, y para comprobar se vuelve a hashear y se compara.</p>
     *
     * @return el codificador BCrypt.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Enseña a Spring Security a buscar usuarios en nuestra base de datos.
     *
     * @param userRepository tabla {@code users}.
     * @return el servicio de usuarios de Spring Security.
     */
    @Bean
    public UserDetailsService userDetailsService(UserRepository userRepository) {
        return new DbUserDetailsService(userRepository);
    }

    /**
     * Crea el {@link AuthenticationManager} que usa el login.
     *
     * <p>Se compone de un solo proveedor, {@link DaoAuthenticationProvider}, que hace dos
     * cosas: carga el usuario con el {@code UserDetailsService} y compara la contraseña
     * recibida con el hash usando el {@code PasswordEncoder}. Si el correo no existe o la
     * contraseña no coincide, lanza una {@code AuthenticationException} genérica (no dice
     * cuál de las dos cosas falló).</p>
     *
     * @param userDetailsService servicio que busca el usuario por correo.
     * @param passwordEncoder    comparador BCrypt.
     * @return el manager listo para usarse en {@code AuthService.login}.
     */
    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder) {
        // En Spring Security 7 el proveedor recibe el UserDetailsService en el constructor.
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    /**
     * Crea el verificador de JWT con la misma clave con la que {@link JwtService} firma.
     *
     * <p>Verificar un JWT tiene dos partes:</p>
     * <ol>
     *   <li><b>La firma</b>: {@code macAlgorithm(HS256)} obliga a que el token venga
     *       firmado con HS256 y con nuestra clave; así no se acepta un token sin firma
     *       ({@code alg: none}), con otro algoritmo o firmado con otra clave.</li>
     *   <li><b>Los datos (claims)</b>: una firma correcta solo dice "lo firmó quien tiene la
     *       clave", no que el contenido tenga sentido. Por eso también se exige:
     *     <ul>
     *       <li>{@code iss} = {@code "clearaccounts"} ({@link JwtService#ISSUER}, la misma
     *           constante con la que se firma): el token es nuestro;</li>
     *       <li>{@code exp} presente y no pasado: un token sin caducidad valdría para
     *           siempre (Spring, por defecto, solo comprueba {@code exp} si viene);</li>
     *       <li>{@code sub} presente y numérico (de 1 a 18 cifras, para que quepa en un
     *           {@code long}): los controladores hacen {@code Long.parseLong(sub)} para
     *           saber el id del usuario, y con {@code sub = "abc"} o sin {@code sub}
     *           acabarían en un 500 en vez de en un 401.</li>
     *     </ul>
     *   </li>
     * </ol>
     *
     * <p>Si algo falla, el filtro del resource server responde 401 {@code UNAUTHORIZED} en
     * JSON (con {@link RestAuthenticationEntryPoint}) y la petición no llega al
     * controlador.</p>
     *
     * @param jwtService servicio que tiene la clave secreta.
     * @return el verificador que usa el resource server.
     */
    @Bean
    public JwtDecoder jwtDecoder(JwtService jwtService) {
        // Validadores por defecto (fechas exp/nbf si vienen) + emisor obligatorio.
        OAuth2TokenValidator<Jwt> defaultsWithIssuer = JwtValidators.createDefaultWithIssuer(JwtService.ISSUER);
        // JwtClaimValidator(nombreDelClaim, condición): el token solo es válido si la
        // condición se cumple con el valor del claim (que es null si el claim no viene).
        OAuth2TokenValidator<Jwt> expRequired = new JwtClaimValidator<Object>(JwtClaimNames.EXP,
                exp -> exp != null);
        OAuth2TokenValidator<Jwt> numericSub = new JwtClaimValidator<String>(JwtClaimNames.SUB,
                sub -> sub != null && sub.matches("^\\d{1,18}$"));
        // DelegatingOAuth2TokenValidator junta varios validadores: el token tiene que pasar
        // TODOS.
        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                List.of(defaultsWithIssuer, expRequired, numericSub));
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtService.secretKey())
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // setJwtValidator SUSTITUYE los validadores por defecto; por eso la lista de arriba
        // incluye también los de JwtValidators.
        decoder.setJwtValidator(validator);
        return decoder;
    }

}
