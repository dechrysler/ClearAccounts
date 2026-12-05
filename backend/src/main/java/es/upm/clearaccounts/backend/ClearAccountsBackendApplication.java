package es.upm.clearaccounts.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Punto de entrada del backend de ClearAccounts.
 *
 * <p>Es la primera clase que se ejecuta cuando arrancamos el servidor. Su única misión es
 * arrancar Spring Boot, que a su vez crea y conecta todas las piezas de la aplicación
 * (controladores, servicios, repositorios, conexión a PostgreSQL...).</p>
 *
 * <p>Existe porque un proyecto Spring Boot siempre necesita una clase "main" con la anotación
 * {@code @SpringBootApplication}. Más adelante, los controladores y servicios se irán
 * añadiendo en sus propios paquetes ({@code auth}, {@code expense}, {@code group}...).</p>
 */
// @SpringBootApplication activa tres cosas a la vez: la configuración automática de Spring Boot
// (crea el servidor web, el pool de conexiones, etc. según las dependencias del pom),
// el escaneo de componentes (busca clases con @Controller, @Service, @Repository en este
// paquete y subpaquetes) y la configuración adicional de la propia clase.
@SpringBootApplication
public class ClearAccountsBackendApplication {

	/**
	 * Método "main" de Java: lo llama la JVM al ejecutar el programa.
	 *
	 * <p>{@link SpringApplication#run(Class, String...)} crea el "contexto" de Spring (el
	 * contenedor donde viven todos los objetos de la aplicación), lo arranca y deja el
	 * servidor escuchando peticiones HTTP hasta que lo paramos con Ctrl+C.</p>
	 *
	 * @param args argumentos de línea de comandos (normalmente vacíos).
	 */
	public static void main(String[] args) {
		SpringApplication.run(ClearAccountsBackendApplication.class, args);
	}

}
