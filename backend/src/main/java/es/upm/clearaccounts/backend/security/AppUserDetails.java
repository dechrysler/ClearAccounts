package es.upm.clearaccounts.backend.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import es.upm.clearaccounts.backend.user.User;

/**
 * Adaptador entre nuestra entidad {@link User} y la interfaz {@code UserDetails} de Spring
 * Security.
 *
 * <p><b>¿Por qué hace falta?</b> Spring Security no conoce nuestra clase {@code User};
 * trabaja con su propio contrato {@code UserDetails}, que solo pide tres cosas: el nombre
 * de usuario, la contraseña (el hash) y los permisos. Esta clase envuelve la entidad y las
 * ofrece. Además guarda el {@link User} completo, así el login puede construir la respuesta
 * {@code {token, user}} sin volver a consultar la base de datos.</p>
 *
 * <p>En este proyecto no usamos roles ni permisos: {@link #getAuthorities()} devuelve una
 * lista vacía. Toda la autorización se reduce a "¿está autenticado?".</p>
 */
public class AppUserDetails implements UserDetails {

    /** Entidad original con todos los datos del usuario (incluido su id). */
    private final User user;

    /**
     * Envuelve la entidad.
     *
     * @param user usuario leído de la base de datos.
     */
    public AppUserDetails(User user) {
        this.user = user;
    }

    /**
     * Devuelve la entidad envuelta.
     *
     * <p>Lo usa {@link es.upm.clearaccounts.backend.auth.AuthService} tras un login
     * correcto para generar el JWT y montar el JSON de respuesta.</p>
     *
     * @return el usuario autenticado.
     */
    public User getUser() {
        return user;
    }

    /**
     * Permisos del usuario. Vacío: aquí todos los usuarios autenticados son iguales.
     *
     * @return una lista vacía de permisos.
     */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }

    /**
     * "Contraseña" que conoce Spring Security: en realidad es el hash BCrypt guardado.
     *
     * <p>Spring lo compara con la contraseña que escribe el usuario usando el
     * {@code PasswordEncoder} configurado; nunca ve la contraseña en claro guardada.</p>
     *
     * @return el hash BCrypt de la contraseña.
     */
    @Override
    public String getPassword() {
        return user.getPasswordHash();
    }

    /**
     * Nombre de usuario para Spring Security: usamos el correo.
     *
     * @return el correo del usuario.
     */
    @Override
    public String getUsername() {
        return user.getEmail();
    }

    /** @return siempre {@code true}: las cuentas no caducan. */
    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    /** @return siempre {@code true}: las cuentas no se bloquean. */
    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    /** @return siempre {@code true}: las credenciales no caducan. */
    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    /** @return siempre {@code true}: todas las cuentas están activas. */
    @Override
    public boolean isEnabled() {
        return true;
    }

}
