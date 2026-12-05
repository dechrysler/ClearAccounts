package es.upm.clearaccounts.backend.security;

import java.util.Locale;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import es.upm.clearaccounts.backend.user.UserRepository;

/**
 * Le dice a Spring Security cómo encontrar un usuario por su "nombre de usuario" (el
 * correo).
 *
 * <p><b>¿Qué es {@code UserDetailsService}?</b> Es la interfaz que Spring Security usa
 * durante el login. El {@code AuthenticationManager} le pasa lo que escribió el usuario y
 * espera un {@code UserDetails} con el hash de la contraseña. Al implementarla nosotros,
 * Spring deja de usar su usuario de pruebas en memoria y consulta nuestra tabla
 * {@code users}.</p>
 *
 * <p>Si el correo no existe se lanza {@link UsernameNotFoundException}. El
 * {@code DaoAuthenticationProvider} la convierte en un error genérico de credenciales, de
 * modo que el cliente no puede distinguir "correo inexistente" de "contraseña mal".</p>
 */
public class DbUserDetailsService implements UserDetailsService {

    /** Acceso a la tabla {@code users}. */
    private final UserRepository userRepository;

    /**
     * Inyecta el repositorio.
     *
     * @param userRepository acceso a la tabla {@code users}.
     */
    public DbUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Busca el usuario por correo.
     *
     * <p>El correo se normaliza (sin espacios y en minúsculas) porque así se guarda en la
     * base de datos: si alguien escribe " Ana@Example.com " debe encontrar la misma cuenta
     * que con "ana@example.com".</p>
     *
     * @param username correo escrito por el usuario.
     * @return el usuario envuelto en {@link AppUserDetails}.
     * @throws UsernameNotFoundException si no hay ninguna cuenta con ese correo.
     */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // Locale.ROOT evita que la conversión a minúsculas dependa del idioma del servidor.
        String email = username.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmail(email)
                .map(AppUserDetails::new)
                // Mensaje genérico: nunca se le enseña al cliente (Spring lo oculta).
                .orElseThrow(() -> new UsernameNotFoundException("No existe una cuenta con ese correo"));
    }

}
