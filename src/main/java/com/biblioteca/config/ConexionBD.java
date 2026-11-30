package com.biblioteca.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Gestor de conexiones JDBC para MySQL 8 de alto rendimiento.
 * Utiliza HikariCP como pool de conexiones para eliminar cuellos de botella de red/sockets
 * y soporta fallback transparente.
 */
public final class ConexionBD {

    private static final Logger logger = LoggerFactory.getLogger(ConexionBD.class);
    private static final String ARCHIVO_PROPIEDADES = "db.properties";

    private static String url;
    private static String usuario;
    private static String clave;
    private static boolean inicializado = false;
    private static HikariDataSource dataSource;

    private ConexionBD() {
        // Constructor privado para clase utilitaria
    }

    private static synchronized void cargarPropiedades() {
        if (inicializado) {
            return;
        }

        Properties props = new Properties();
        try (InputStream input = ConexionBD.class.getClassLoader().getResourceAsStream(ARCHIVO_PROPIEDADES)) {
            if (input == null) {
                String error = "No se encontró el archivo '" + ARCHIVO_PROPIEDADES + "' en el classpath. " +
                        "Cree dicho archivo en src/main/resources/ copiando el archivo db.properties.example.";
                logger.error(error);
                throw new IllegalStateException(error);
            }

            props.load(input);
            url = props.getProperty("db.url");
            usuario = props.getProperty("db.user");
            clave = props.getProperty("db.password");

            if (url == null || url.trim().isEmpty() ||
                usuario == null || usuario.trim().isEmpty() ||
                clave == null) {
                String error = "El archivo '" + ARCHIVO_PROPIEDADES + "' tiene credenciales incompletas. " +
                        "Asegúrese de definir 'db.url', 'db.user' y 'db.password'.";
                logger.error(error);
                throw new IllegalStateException(error);
            }

            // Registrar driver explícitamente para mayor robustez
            Class.forName("com.mysql.cj.jdbc.Driver");

            // Inicializar Pool de Conexiones HikariCP
            inicializarPool();

            inicializado = true;
            logger.info("Configuración de base de datos y pool de conexiones cargados correctamente. Conectando a {}", url);

        } catch (IOException e) {
            String error = "Error al leer el archivo de propiedades de base de datos: " + ARCHIVO_PROPIEDADES;
            logger.error(error, e);
            throw new IllegalStateException(error, e);
        } catch (ClassNotFoundException e) {
            String error = "No se encontró el controlador JDBC de MySQL (com.mysql.cj.jdbc.Driver)";
            logger.error(error, e);
            throw new IllegalStateException(error, e);
        }
    }

    private static void inicializarPool() {
        try {
            HikariConfig config = new HikariConfig();
            config.setPoolName("BibliotecaHikariPool");
            config.setJdbcUrl(url);
            config.setUsername(usuario);
            config.setPassword(clave);
            config.setDriverClassName("com.mysql.cj.jdbc.Driver");

            // Configuración del tamaño del pool de conexiones para evitar cuellos de botella
            config.setMaximumPoolSize(10);
            config.setMinimumIdle(2);
            config.setIdleTimeout(30000); // 30 segundos
            config.setConnectionTimeout(5000); // 5 segundos máximo para evitar bloquear la UI
            config.setMaxLifetime(1800000); // 30 minutos

            // Optimizaciones de caché de sentencias preparadas para MySQL
            config.addDataSourceProperty("cachePrepStmts", "true");
            config.addDataSourceProperty("prepStmtCacheSize", "250");
            config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
            config.addDataSourceProperty("useServerPrepStmts", "true");
            config.addDataSourceProperty("useLocalSessionState", "true");
            config.addDataSourceProperty("rewriteBatchedStatements", "true");
            config.addDataSourceProperty("cacheResultSetMetadata", "true");
            config.addDataSourceProperty("cacheServerConfiguration", "true");
            config.addDataSourceProperty("elideSetAutoCommits", "true");
            config.addDataSourceProperty("maintainTimeStats", "false");

            dataSource = new HikariDataSource(config);
            logger.info("Pool de conexiones HikariCP inicializado exitosamente (MaxPool: 10, MinIdle: 2)");
        } catch (Exception ex) {
            logger.warn("No se pudo iniciar el pool HikariCP (usando fallback directo): {}", ex.getMessage());
            dataSource = null;
        }
    }

    /**
     * Obtiene una conexión activa de la base de datos MySQL (desde el pool HikariCP o fallback).
     *
     * @return Connection activa
     * @throws SQLException Si ocurre un error al conectar con el servidor
     */
    public static Connection obtenerConexion() throws SQLException {
        if (!inicializado) {
            cargarPropiedades();
        }

        if (dataSource != null && !dataSource.isClosed()) {
            return dataSource.getConnection();
        }
        return DriverManager.getConnection(url, usuario, clave);
    }

    /**
     * Cierra el pool de conexiones al apagar la aplicación.
     */
    public static synchronized void cerrarPool() {
        if (dataSource != null && !dataSource.isClosed()) {
            logger.info("Cerrando pool de conexiones HikariCP...");
            dataSource.close();
            dataSource = null;
            inicializado = false;
        }
    }

    /**
     * Obtiene la instancia del DataSource del pool para monitoreo.
     */
    public static HikariDataSource getDataSource() {
        if (!inicializado) {
            cargarPropiedades();
        }
        return dataSource;
    }

    /**
     * Obtiene la URL JDBC de conexión activa.
     *
     * @return Cadena con la URL JDBC
     */
    public static String getUrl() {
        if (!inicializado) {
            cargarPropiedades();
        }
        return url;
    }

    /**
     * Obtiene el nombre de usuario de conexión configurado.
     *
     * @return Nombre de usuario de base de datos
     */
    public static String getUsuario() {
        if (!inicializado) {
            cargarPropiedades();
        }
        return usuario;
    }
}

