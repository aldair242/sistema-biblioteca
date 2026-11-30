package com.biblioteca.util;

import com.biblioteca.config.ConexionBD;
import com.google.common.base.Stopwatch;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Monitor centralizado de rendimiento, estado de servidores/JVM,
 * pool de conexiones y detección temprana de cuellos de botella.
 */
public final class MonitorSistema {

    private static final Logger logger = LoggerFactory.getLogger(MonitorSistema.class);
    private static final long UMBRAL_ALERTA_MS = 800; // Alerta si una operación excede 800ms
    private static final long TIEMPO_ARRANQUE_MS = System.currentTimeMillis();

    private MonitorSistema() {
        // Clase utilitaria
    }

    /**
     * @return Tiempo de actividad ininterrumpida de la aplicación en formato HHh MMm SSs
     */
    public static String getUptimeFormateado() {
        long segs = (System.currentTimeMillis() - TIEMPO_ARRANQUE_MS) / 1000;
        long h = segs / 3600;
        long m = (segs % 3600) / 60;
        long s = segs % 60;
        return String.format("%02dh %02dm %02ds", h, m, s);
    }

    /**
     * Ejecuta una operación midiendo su tiempo de respuesta y alertando si detecta cuello de botella.
     *
     * @param operacion Nombre de la acción monitoreada
     * @param tarea     Función con retorno
     * @param <T>       Tipo de retorno
     * @return Resultado de la operación
     */
    public static <T> T medir(String operacion, Supplier<T> tarea) {
        Stopwatch cronometro = Stopwatch.createStarted();
        try {
            return tarea.get();
        } finally {
            cronometro.stop();
            long transcurridoMs = cronometro.elapsed(TimeUnit.MILLISECONDS);
            if (transcurridoMs >= UMBRAL_ALERTA_MS) {
                logger.warn("[MONITOR - CUELLO DE BOTELLA] '{}' tardó {} ms (superó el umbral de {} ms). " +
                                "Estado del Pool: [Activas: {}, Inactivas: {}, Esperando: {}]",
                        operacion, transcurridoMs, UMBRAL_ALERTA_MS,
                        getConexionesActivas(), getConexionesInactivas(), getHilosEsperandoConexion());
            } else {
                logger.debug("[MONITOR] '{}' completada en {} ms", operacion, transcurridoMs);
            }
        }
    }

    /**
     * Ejecuta una acción sin retorno midiendo su tiempo de ejecución.
     */
    public static void medir(String operacion, Runnable tarea) {
        medir(operacion, () -> {
            tarea.run();
            return null;
        });
    }

    /**
     * @return Conexiones actualmente en uso por la aplicación
     */
    public static int getConexionesActivas() {
        HikariPoolMXBean mxBean = getPoolMXBean();
        return mxBean != null ? mxBean.getActiveConnections() : 0;
    }

    /**
     * @return Conexiones inactivas disponibles inmediatamente en el pool
     */
    public static int getConexionesInactivas() {
        HikariPoolMXBean mxBean = getPoolMXBean();
        return mxBean != null ? mxBean.getIdleConnections() : 0;
    }

    /**
     * @return Hilos que están esperando obtener una conexión de base de datos
     */
    public static int getHilosEsperandoConexion() {
        HikariPoolMXBean mxBean = getPoolMXBean();
        return mxBean != null ? mxBean.getThreadsAwaitingConnection() : 0;
    }

    /**
     * @return Memoria RAM utilizada actualmente por la JVM en Megabytes
     */
    public static long getMemoriaUsadaMb() {
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
    }

    /**
     * @return Memoria RAM total asignada a la JVM en Megabytes
     */
    public static long getMemoriaTotalMb() {
        return Runtime.getRuntime().totalMemory() / (1024 * 1024);
    }

    /**
     * @return Memoria RAM máxima permitida para la JVM en Megabytes
     */
    public static long getMemoriaMaximaMb() {
        return Runtime.getRuntime().maxMemory() / (1024 * 1024);
    }

    /**
     * @return Número de hilos activos en el grupo actual
     */
    public static int getHilosActivos() {
        return Thread.activeCount();
    }

    private static HikariPoolMXBean getPoolMXBean() {
        HikariDataSource ds = ConexionBD.getDataSource();
        if (ds != null && !ds.isClosed()) {
            return ds.getHikariPoolMXBean();
        }
        return null;
    }

    /**
     * Mide la latencia de respuesta de la base de datos MySQL en milisegundos ejecutando un ping activo (SELECT 1).
     *
     * @return Latencia en milisegundos, o -1.0 si la base de datos no responde
     */
    public static double medirLatenciaBD() {
        Stopwatch sw = Stopwatch.createStarted();
        try (java.sql.Connection conn = ConexionBD.obtenerConexion();
             java.sql.PreparedStatement ps = conn.prepareStatement("SELECT 1");
             java.sql.ResultSet rs = ps.executeQuery()) {
            sw.stop();
            return sw.elapsed(TimeUnit.NANOSECONDS) / 1_000_000.0;
        } catch (Exception e) {
            logger.warn("Fallo al medir latencia de base de datos: {}", e.getMessage());
            return -1.0;
        }
    }

    /**
     * Solicita la recolección de basura a la JVM para liberar memoria RAM.
     *
     * @return Megabytes de memoria RAM recuperados
     */
    public static long solicitarLiberacionMemoria() {
        long antes = getMemoriaUsadaMb();
        System.gc();
        System.runFinalization();
        long despues = getMemoriaUsadaMb();
        long recuperado = Math.max(0, antes - despues);
        logger.info("Recolección de basura solicitada manualmente. Memoria recuperada: {} MB", recuperado);
        return recuperado;
    }

    /**
     * Clase con el resultado de una prueba de estrés y carga del pool.
     */
    public static class ResultadoBenchmark {
        private final int consultasTotales;
        private final int exitosas;
        private final long tiempoTotalMs;
        private final double tps;
        private final double latenciaPromedioMs;

        public ResultadoBenchmark(int consultasTotales, int exitosas, long tiempoTotalMs, double tps, double latenciaPromedioMs) {
            this.consultasTotales = consultasTotales;
            this.exitosas = exitosas;
            this.tiempoTotalMs = tiempoTotalMs;
            this.tps = tps;
            this.latenciaPromedioMs = latenciaPromedioMs;
        }

        public int getConsultasTotales() { return consultasTotales; }
        public int getExitosas() { return exitosas; }
        public long getTiempoTotalMs() { return tiempoTotalMs; }
        public double getTps() { return tps; }
        public double getLatenciaPromedioMs() { return latenciaPromedioMs; }
    }

    /**
     * Ejecuta una prueba de estrés y concurrencia sobre el pool de conexiones HikariCP.
     *
     * @param totalConsultas      Número de transacciones a simular
     * @param hilosConcurrentes   Número de hilos de trabajo paralelos
     * @return Resultado con métricas de rendimiento y throughput
     */
    public static ResultadoBenchmark ejecutarBenchmark(int totalConsultas, int hilosConcurrentes) {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(hilosConcurrentes);
        java.util.concurrent.atomic.AtomicInteger exitosas = new java.util.concurrent.atomic.AtomicInteger(0);

        Stopwatch sw = Stopwatch.createStarted();
        java.util.List<java.util.concurrent.Future<?>> futuros = new java.util.ArrayList<>();

        for (int i = 0; i < totalConsultas; i++) {
            futuros.add(pool.submit(() -> {
                try (java.sql.Connection conn = ConexionBD.obtenerConexion();
                     java.sql.PreparedStatement ps = conn.prepareStatement("SELECT 1");
                     java.sql.ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        exitosas.incrementAndGet();
                    }
                } catch (Exception ex) {
                    // Fallo contado
                }
            }));
        }

        for (java.util.concurrent.Future<?> f : futuros) {
            try {
                f.get(10, TimeUnit.SECONDS);
            } catch (Exception ignored) {}
        }
        pool.shutdown();
        sw.stop();

        long tiempoMs = Math.max(1, sw.elapsed(TimeUnit.MILLISECONDS));
        double tps = (exitosas.get() * 1000.0) / tiempoMs;
        double latenciaProm = exitosas.get() > 0 ? (double) tiempoMs / exitosas.get() : 0.0;

        logger.info("Benchmark finalizado: {}/{} exitosas en {} ms (TPS: {:.1f})",
                exitosas.get(), totalConsultas, tiempoMs, tps);

        return new ResultadoBenchmark(totalConsultas, exitosas.get(), tiempoMs, tps, latenciaProm);
    }

    /**
     * Genera un informe resumido del estado del sistema, memoria y conexiones para logs y diagnóstico.
     *
     * @return Cadena con el diagnóstico completo
     */
    public static String generarDiagnostico() {
        return String.format(
                "--- ESTADO Y SALUD DEL SISTEMA ---%n" +
                "• Memoria JVM: %d MB usada / %d MB asignada (Máx: %d MB)%n" +
                "• Hilos JVM activos: %d%n" +
                "• Pool BD (HikariCP): %d activas, %d inactivas, %d en espera%n" +
                "• Procesadores disponibles: %d%n" +
                "----------------------------------",
                getMemoriaUsadaMb(), getMemoriaTotalMb(), getMemoriaMaximaMb(),
                getHilosActivos(),
                getConexionesActivas(), getConexionesInactivas(), getHilosEsperandoConexion(),
                Runtime.getRuntime().availableProcessors()
        );
    }
}
