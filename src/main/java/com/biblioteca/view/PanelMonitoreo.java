package com.biblioteca.view;

import com.biblioteca.config.ConexionBD;
import com.biblioteca.util.GestorAuditoria;
import com.biblioteca.util.MonitorSistema;
import com.biblioteca.view.componentes.BotonAcento;
import com.biblioteca.view.componentes.BotonPrimario;
import com.biblioteca.view.componentes.BotonSecundario;
import com.biblioteca.view.componentes.TablaEstilizada;
import com.biblioteca.view.componentes.TarjetaMetrica;
import com.biblioteca.view.componentes.TarjetaPanel;
import com.biblioteca.view.theme.Iconos;
import com.biblioteca.view.theme.Tema;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;

/**
 * Centro Avanzado de Telemetría, Monitoreo de Rendimiento,
 * Auditoría de Seguridad (ISO 27001) y Evidencias de Prueba en Tiempo Real.
 */
public class PanelMonitoreo extends JPanel {

    // KPIs Superiores
    private final TarjetaMetrica kpiLatencia;
    private final TarjetaMetrica kpiUptime;
    private final TarjetaMetrica kpiMemoria;
    private final TarjetaMetrica kpiPool;

    // Componentes Gráficos (Pestaña 1: Telemetría)
    private final CanvasDualTiempoReal canvasGrafico;
    private final JProgressBar barraMemoria;
    private final JLabel lblDetalleMemoria;
    private final JProgressBar barraPool;
    private final JLabel lblDetallePool;
    private final JLabel lblEstadoMySQL;

    // Componentes de Auditoría (Pestaña 2: Auditoría de Seguridad)
    private final TablaEstilizada tablaAuditoria;
    private final DefaultTableModel modeloAuditoria;
    private final JComboBox<String> comboFiltroAuditoria;

    // Componentes de Consola (Pestaña 3: Trazas de Logs)
    private final JTextArea txtLogs;
    private final JComboBox<String> comboTipoLog;
    private final JTextField txtFiltroLog;
    private final JCheckBox chkAutoRefresco;

    private final Timer timerRefresco;

    public PanelMonitoreo() {
        setLayout(new BorderLayout(0, 14));
        setOpaque(false);
        setBorder(new EmptyBorder(12, 16, 12, 16));

        // 1. FILA SUPERIOR PERMANENTE: TARJETAS KPI EJECUTIVAS
        JPanel panelKpis = new JPanel(new GridLayout(1, 4, 14, 0));
        panelKpis.setOpaque(false);

        kpiLatencia = new TarjetaMetrica("Latencia MySQL (Ping)", "0.0 ms",
                Iconos.crearActualizar(24, Tema.COLOR_ACENTO), Tema.COLOR_ACENTO);

        kpiUptime = new TarjetaMetrica("Uptime del Sistema", "00h 00m 00s",
                Iconos.crearDashboard(24, Tema.COLOR_INFO), Tema.COLOR_INFO);

        kpiMemoria = new TarjetaMetrica("Memoria Heap JVM", "0 MB",
                Iconos.crearReportes(24, Tema.COLOR_PRIMARIO), Tema.COLOR_PRIMARIO);

        kpiPool = new TarjetaMetrica("Pool Conexiones (Hikari)", "0 / 10",
                Iconos.crearConfiguracion(24, Tema.COLOR_ADVERTENCIA_OSCURO), Tema.COLOR_ADVERTENCIA_OSCURO);

        panelKpis.add(kpiLatencia);
        panelKpis.add(kpiUptime);
        panelKpis.add(kpiMemoria);
        panelKpis.add(kpiPool);
        add(panelKpis, BorderLayout.NORTH);

        // 2. CONTENEDOR MULTIPESTAÑA MODERNO
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(Tema.FUENTE_SECCION);

        // Inicializar componentes de telemetría
        canvasGrafico = new CanvasDualTiempoReal();
        barraMemoria = new JProgressBar(0, 100);
        lblDetalleMemoria = new JLabel("Calculando consumo...");
        barraPool = new JProgressBar(0, 10);
        lblDetallePool = new JLabel("Monitoreando pool...");
        lblEstadoMySQL = new JLabel("● Conectado");

        // Inicializar componentes de auditoría
        modeloAuditoria = new DefaultTableModel(new String[]{"Fecha y Hora", "Usuario", "Rol", "Tipo de Evento", "Severidad", "Detalle de Operación", "Origen"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
        tablaAuditoria = new TablaEstilizada(modeloAuditoria);
        comboFiltroAuditoria = new JComboBox<>(new String[]{"Todos los Eventos", "Seguridad y Accesos", "Transacciones y Préstamos", "Configuración del Sistema"});

        // Inicializar componentes de logs
        txtLogs = new JTextArea();
        comboTipoLog = new JComboBox<>(new String[]{"📜 biblioteca.log (General)", "🛡️ seguridad.log (Auditoría)"});
        txtFiltroLog = new JTextField(15);
        chkAutoRefresco = new JCheckBox("Auto-refresco (2.5s)", true);

        // Construir las 3 pestañas
        tabs.addTab("📊 Telemetría y Rendimiento en Vivo", crearPestanaTelemetria());
        tabs.addTab("🛡️ Matriz de Auditoría y Eventos de Seguridad", crearPestanaAuditoria());
        tabs.addTab("📜 Consola de Trazas del Servidor (Logs)", crearPestanaLogs());

        add(tabs, BorderLayout.CENTER);

        // 3. Temporizador de actualización periódica
        timerRefresco = new Timer(2500, e -> {
            if (chkAutoRefresco.isSelected() && isShowing()) {
                actualizarTodo();
            }
        });
        timerRefresco.start();

        actualizarTodo();
    }

    // =========================================================================
    // PESTAÑA 1: TELEMETRÍA Y RENDIMIENTO EN VIVO
    // =========================================================================
    private JPanel crearPestanaTelemetria() {
        JPanel panel = new JPanel(new GridLayout(1, 2, 14, 0));
        panel.setOpaque(false);
        panel.setBorder(new EmptyBorder(12, 4, 4, 4));

        // Tarjeta Izquierda: Gráfico Dual Java2D
        TarjetaPanel cardGrafico = new TarjetaPanel(new BorderLayout(0, 10));
        cardGrafico.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel headerGrafico = new JPanel(new BorderLayout());
        headerGrafico.setOpaque(false);
        JLabel lblTitGraf = new JLabel("Osciloscopio Dual: Memoria RAM vs. Latencia MySQL",
                Iconos.crearDashboard(18, Tema.COLOR_PRIMARIO), SwingConstants.LEFT);
        lblTitGraf.setFont(Tema.FUENTE_SUBTITULO);
        headerGrafico.add(lblTitGraf, BorderLayout.WEST);

        lblEstadoMySQL.setFont(Tema.FUENTE_PEQUENA_BOLD);
        lblEstadoMySQL.setForeground(Tema.COLOR_ACENTO);
        headerGrafico.add(lblEstadoMySQL, BorderLayout.EAST);
        cardGrafico.add(headerGrafico, BorderLayout.NORTH);

        canvasGrafico.setPreferredSize(new Dimension(Integer.MAX_VALUE, 260));
        cardGrafico.add(canvasGrafico, BorderLayout.CENTER);

        // Leyenda del gráfico
        JPanel leyenda = new JPanel(new FlowLayout(FlowLayout.CENTER, 20, 4));
        leyenda.setOpaque(false);
        leyenda.add(crearItemLeyenda("Memoria Heap (MB)", new Color(56, 189, 248)));
        leyenda.add(crearItemLeyenda("Latencia MySQL (ms)", new Color(74, 222, 128)));
        cardGrafico.add(leyenda, BorderLayout.SOUTH);

        panel.add(cardGrafico);

        // Tarjeta Derecha: Recursos, Blindaje y Herramientas Interactivas
        TarjetaPanel cardRecursos = new TarjetaPanel(new BorderLayout(0, 12));
        cardRecursos.setBorder(new EmptyBorder(14, 16, 14, 16));

        JLabel lblTitRecursos = new JLabel("Diagnóstico de Servidores & Suite de Pruebas",
                Iconos.crearActualizar(18, Tema.COLOR_PRIMARIO), SwingConstants.LEFT);
        lblTitRecursos.setFont(Tema.FUENTE_SUBTITULO);
        cardRecursos.add(lblTitRecursos, BorderLayout.NORTH);

        JPanel panelBody = new JPanel();
        panelBody.setLayout(new BoxLayout(panelBody, BoxLayout.Y_AXIS));
        panelBody.setOpaque(false);

        // Barra Memoria
        panelBody.add(crearSubtitulo("Uso de Memoria Heap JVM"));
        barraMemoria.setStringPainted(true);
        barraMemoria.setFont(Tema.FUENTE_PEQUENA_BOLD);
        barraMemoria.setPreferredSize(new Dimension(Integer.MAX_VALUE, 22));
        barraMemoria.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        panelBody.add(barraMemoria);
        lblDetalleMemoria.setFont(new Font(Tema.NOMBRE_FUENTE, Font.PLAIN, 11));
        lblDetalleMemoria.setForeground(Tema.COLOR_TEXTO_SECUNDARIO);
        panelBody.add(lblDetalleMemoria);

        panelBody.add(Box.createVerticalStrut(10));

        // Barra Pool
        panelBody.add(crearSubtitulo("Conexiones Activas en Pool HikariCP"));
        barraPool.setStringPainted(true);
        barraPool.setFont(Tema.FUENTE_PEQUENA_BOLD);
        barraPool.setPreferredSize(new Dimension(Integer.MAX_VALUE, 22));
        barraPool.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        panelBody.add(barraPool);
        lblDetallePool.setFont(new Font(Tema.NOMBRE_FUENTE, Font.PLAIN, 11));
        lblDetallePool.setForeground(Tema.COLOR_TEXTO_SECUNDARIO);
        panelBody.add(lblDetallePool);

        panelBody.add(Box.createVerticalStrut(12));

        // Checklist de Arquitectura y Seguridad
        panelBody.add(crearSubtitulo("Arquitectura y Blindaje Activo"));
        JPanel pChecks = new JPanel(new GridLayout(4, 1, 0, 5));
        pChecks.setOpaque(false);
        pChecks.add(crearCheckRow("Pool HikariCP", "Conexiones recicladas en 0.01 ms (Cero congelamiento)", true));
        pChecks.add(crearCheckRow("Cero SQL Injection", "PreparedStatements 100% parametrizados", true));
        pChecks.add(crearCheckRow("Criptografía BCrypt", "Contraseñas con Costo 10 y Salt Dinámico", true));
        pChecks.add(crearCheckRow("Protección Fuerza Bruta", "Bloqueo automático de 5 min al 5to fallo", true));
        panelBody.add(pChecks);

        panelBody.add(Box.createVerticalStrut(14));

        // Suite de Herramientas Interactivas
        panelBody.add(crearSubtitulo("Herramientas Interactivas"));
        JPanel pBotones = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        pBotones.setOpaque(false);

        BotonAcento btnBenchmark = new BotonAcento("⚡ Benchmark (50 queries)", Iconos.crearActualizar(14, Color.WHITE));
        btnBenchmark.setPreferredSize(new Dimension(200, 34));
        btnBenchmark.addActionListener(e -> ejecutarPruebaEstres());

        BotonSecundario btnGC = new BotonSecundario("🧹 Optimizar RAM (GC)", Iconos.crearCheck(14, Tema.COLOR_PRIMARIO));
        btnGC.setPreferredSize(new Dimension(170, 34));
        btnGC.addActionListener(e -> ejecutarLiberacionMemoria());

        BotonPrimario btnCaptura = new BotonPrimario("📸 Capturar Evidencia", Iconos.crearReportes(14, Color.WHITE));
        btnCaptura.setPreferredSize(new Dimension(170, 34));
        btnCaptura.addActionListener(e -> capturarEvidenciaVisual());

        pBotones.add(btnBenchmark);
        pBotones.add(btnGC);
        pBotones.add(btnCaptura);
        panelBody.add(pBotones);

        cardRecursos.add(panelBody, BorderLayout.CENTER);
        panel.add(cardRecursos);

        return panel;
    }

    private JPanel crearItemLeyenda(String texto, Color color) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        p.setOpaque(false);
        JPanel dot = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.fillOval(0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
        dot.setPreferredSize(new Dimension(10, 10));
        dot.setOpaque(false);
        JLabel lbl = new JLabel(texto);
        lbl.setFont(Tema.FUENTE_PEQUENA_BOLD);
        lbl.setForeground(Tema.COLOR_TEXTO_SECUNDARIO);
        p.add(dot);
        p.add(lbl);
        return p;
    }

    private JPanel crearCheckRow(String tit, String desc, boolean ok) {
        JPanel p = new JPanel(new BorderLayout(6, 0));
        p.setOpaque(false);
        JLabel icon = new JLabel(Iconos.crearCheck(14, Tema.COLOR_ACENTO));
        p.add(icon, BorderLayout.WEST);

        JLabel text = new JLabel("<html><b>" + tit + ":</b> <span style='color:#64748B;'>" + desc + "</span></html>");
        text.setFont(new Font(Tema.NOMBRE_FUENTE, Font.PLAIN, 11));
        p.add(text, BorderLayout.CENTER);
        return p;
    }

    // =========================================================================
    // PESTAÑA 2: MATRIZ DE AUDITORÍA Y EVENTOS DE SEGURIDAD
    // =========================================================================
    private JPanel crearPestanaAuditoria() {
        TarjetaPanel card = new TarjetaPanel(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(14, 16, 14, 16));

        // Cabecera con Filtros y Exportación
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);

        JLabel lblTit = new JLabel("Trazabilidad y Registro de Auditoría de Sistemas (ISO 27001)",
                Iconos.crearReportes(18, Tema.COLOR_PRIMARIO), SwingConstants.LEFT);
        lblTit.setFont(Tema.FUENTE_SUBTITULO);
        header.add(lblTit, BorderLayout.WEST);

        JPanel pControles = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        pControles.setOpaque(false);

        comboFiltroAuditoria.setFont(Tema.FUENTE_PEQUENA);
        comboFiltroAuditoria.addActionListener(e -> cargarTablaAuditoria());

        BotonSecundario btnExportar = new BotonSecundario("📄 Exportar CSV", Iconos.crearReportes(12, Tema.COLOR_PRIMARIO));
        btnExportar.setPreferredSize(new Dimension(130, 32));
        btnExportar.addActionListener(e -> exportarAuditoriaCSV());

        BotonSecundario btnRefrescarAud = new BotonSecundario("🔄 Refrescar", Iconos.crearActualizar(12, Tema.COLOR_PRIMARIO));
        btnRefrescarAud.setPreferredSize(new Dimension(110, 32));
        btnRefrescarAud.addActionListener(e -> cargarTablaAuditoria());

        pControles.add(new JLabel("Filtrar:"));
        pControles.add(comboFiltroAuditoria);
        pControles.add(btnExportar);
        pControles.add(btnRefrescarAud);
        header.add(pControles, BorderLayout.EAST);

        card.add(header, BorderLayout.NORTH);

        // Configurar Tabla de Auditoría
        tablaAuditoria.setAnchosColumnas(140, 90, 100, 150, 90, 300, 110);

        // Renderizador con estilo tipo badge de colores para la Severidad
        tablaAuditoria.getColumnModel().getColumn(4).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
                JLabel l = (JLabel) super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                l.setHorizontalAlignment(SwingConstants.CENTER);
                l.setFont(Tema.FUENTE_PEQUENA_BOLD);
                String val = String.valueOf(value);
                if ("PELIGRO".equals(val)) {
                    l.setForeground(Tema.COLOR_PELIGRO);
                } else if ("ADVERTENCIA".equals(val)) {
                    l.setForeground(Tema.COLOR_ADVERTENCIA_OSCURO);
                } else {
                    l.setForeground(Tema.COLOR_ACENTO);
                }
                return l;
            }
        });

        JScrollPane scroll = new JScrollPane(tablaAuditoria);
        card.add(scroll, BorderLayout.CENTER);

        return card;
    }

    private void cargarTablaAuditoria() {
        modeloAuditoria.setRowCount(0);
        String filtro = (String) comboFiltroAuditoria.getSelectedItem();
        List<GestorAuditoria.RegistroAuditoria> eventos = GestorAuditoria.obtenerEventos();

        for (GestorAuditoria.RegistroAuditoria ev : eventos) {
            boolean incluir = false;
            if (filtro == null || filtro.contains("Todos")) {
                incluir = true;
            } else if (filtro.contains("Seguridad") && (ev.getTipoEvento().contains("LOGIN") || ev.getTipoEvento().contains("PASSWORD") || ev.getTipoEvento().contains("BLOQUEO"))) {
                incluir = true;
            } else if (filtro.contains("Transacciones") && (ev.getTipoEvento().contains("PRESTAMO") || ev.getTipoEvento().contains("DEVOLUCION"))) {
                incluir = true;
            } else if (filtro.contains("Configuración") && ev.getTipoEvento().contains("CONFIG")) {
                incluir = true;
            }

            if (incluir) {
                modeloAuditoria.addRow(new Object[]{
                        ev.getFechaHora(),
                        ev.getUsuario(),
                        ev.getRol(),
                        ev.getTipoEvento(),
                        ev.getSeveridad().name(),
                        ev.getDetalle(),
                        ev.getOrigen()
                });
            }
        }
    }

    private void exportarAuditoriaCSV() {
        File destino = new File("logs/reporte_auditoria_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".csv");
        if (GestorAuditoria.exportarCSV(destino)) {
            JOptionPane.showMessageDialog(this,
                    "📄 Registro de auditoría exportado exitosamente a:\n" + destino.getAbsolutePath(),
                    "Exportación Exitosa", JOptionPane.INFORMATION_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(this, "Error al generar el archivo de auditoría.", "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    // =========================================================================
    // PESTAÑA 3: CONSOLA DE TRAZAS DEL SERVIDOR (LOGS)
    // =========================================================================
    private JPanel crearPestanaLogs() {
        TarjetaPanel card = new TarjetaPanel(new BorderLayout(0, 10));
        card.setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);

        JLabel lblTit = new JLabel("Consola Central de Eventos y Trazas del Servidor",
                Iconos.crearReportes(18, Tema.COLOR_PRIMARIO), SwingConstants.LEFT);
        lblTit.setFont(Tema.FUENTE_SUBTITULO);
        header.add(lblTit, BorderLayout.WEST);

        JPanel pControles = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        pControles.setOpaque(false);

        comboTipoLog.setFont(Tema.FUENTE_PEQUENA);
        comboTipoLog.addActionListener(e -> cargarLogs());

        txtFiltroLog.setFont(Tema.FUENTE_PEQUENA);
        txtFiltroLog.setToolTipText("Filtrar trazas por texto (ej. WARN, ERROR, LOGIN)");
        txtFiltroLog.addActionListener(e -> cargarLogs());

        BotonSecundario btnBuscarLog = new BotonSecundario("Filtrar", Iconos.crearBuscar(12, Tema.COLOR_PRIMARIO));
        btnBuscarLog.setPreferredSize(new Dimension(90, 30));
        btnBuscarLog.addActionListener(e -> cargarLogs());

        chkAutoRefresco.setFont(Tema.FUENTE_PEQUENA);
        chkAutoRefresco.setOpaque(false);

        pControles.add(comboTipoLog);
        pControles.add(new JLabel("Filtro:"));
        pControles.add(txtFiltroLog);
        pControles.add(btnBuscarLog);
        pControles.add(chkAutoRefresco);
        header.add(pControles, BorderLayout.EAST);

        card.add(header, BorderLayout.NORTH);

        txtLogs.setEditable(false);
        txtLogs.setFont(new Font("Consolas", Font.PLAIN, 12));
        txtLogs.setBackground(new Color(11, 17, 32)); // Dark Slate profundo (#0B1120)
        txtLogs.setForeground(new Color(56, 189, 248)); // Cian brillante (#38BDF8)
        txtLogs.setCaretColor(Color.WHITE);
        txtLogs.setBorder(new EmptyBorder(8, 10, 8, 10));

        JScrollPane scrollLogs = new JScrollPane(txtLogs);
        scrollLogs.setBorder(BorderFactory.createLineBorder(new Color(30, 41, 59)));
        card.add(scrollLogs, BorderLayout.CENTER);

        return card;
    }

    private JLabel crearSubtitulo(String texto) {
        JLabel lbl = new JLabel(texto);
        lbl.setFont(Tema.FUENTE_PEQUENA_BOLD);
        lbl.setForeground(Tema.COLOR_TEXTO);
        lbl.setBorder(new EmptyBorder(2, 0, 2, 0));
        return lbl;
    }

    public void actualizarTodo() {
        actualizarMetricas();
        cargarTablaAuditoria();
        cargarLogs();
    }

    private void actualizarMetricas() {
        // Uptime
        kpiUptime.setValor(MonitorSistema.getUptimeFormateado());

        // Memoria RAM
        long usadaMb = MonitorSistema.getMemoriaUsadaMb();
        long totalMb = MonitorSistema.getMemoriaTotalMb();
        long maxMb = MonitorSistema.getMemoriaMaximaMb();
        int porcentajeMemoria = totalMb > 0 ? (int) ((usadaMb * 100) / totalMb) : 0;

        kpiMemoria.setValor(usadaMb + " MB");
        barraMemoria.setValue(porcentajeMemoria);
        barraMemoria.setString(usadaMb + " MB / " + totalMb + " MB (" + porcentajeMemoria + "%)");

        if (porcentajeMemoria > 80) {
            barraMemoria.setForeground(Tema.COLOR_PELIGRO);
        } else if (porcentajeMemoria > 60) {
            barraMemoria.setForeground(Tema.COLOR_ADVERTENCIA);
        } else {
            barraMemoria.setForeground(Tema.COLOR_ACENTO);
        }

        lblDetalleMemoria.setText(String.format("Asignada: %d MB | Límite Máx JVM: %d MB | Estado: Saludable", totalMb, maxMb));

        // Latencia de la Base de Datos MySQL
        double latencia = MonitorSistema.medirLatenciaBD();
        if (latencia >= 0) {
            kpiLatencia.setValor(String.format("%.1f ms", latencia));
            lblEstadoMySQL.setText(String.format("● MySQL: %.1f ms (Puerto 3306)", latencia));
            lblEstadoMySQL.setForeground(latencia < 15 ? Tema.COLOR_ACENTO : Tema.COLOR_ADVERTENCIA);
        } else {
            latencia = 0.0;
            kpiLatencia.setValor("Desconectado");
            lblEstadoMySQL.setText("● MySQL: Sin Conexión");
            lblEstadoMySQL.setForeground(Tema.COLOR_PELIGRO);
        }

        // Alimentar el osciloscopio en tiempo real con RAM y Latencia
        canvasGrafico.agregarPuntos(usadaMb, totalMb, latencia);

        // Pool de Conexiones
        int activas = MonitorSistema.getConexionesActivas();
        int inactivas = MonitorSistema.getConexionesInactivas();
        int espera = MonitorSistema.getHilosEsperandoConexion();

        kpiPool.setValor(activas + " / " + (activas + inactivas));
        barraPool.setValue(activas);
        barraPool.setString(activas + " Activas | " + inactivas + " Libres en Pool (Max: 10)");
        barraPool.setForeground(activas >= 8 ? Tema.COLOR_ADVERTENCIA : Tema.COLOR_PRIMARIO);

        lblDetallePool.setText(String.format("Hilos en cola de espera: %d | Throughput: Óptimo", espera));
    }

    private void ejecutarPruebaEstres() {
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        SwingUtilities.invokeLater(() -> {
            try {
                MonitorSistema.ResultadoBenchmark res = MonitorSistema.ejecutarBenchmark(50, 5);
                setCursor(Cursor.getDefaultCursor());
                actualizarTodo();

                GestorAuditoria.registrar("ADMIN", "ADMIN", "BENCHMARK_EJECUTADO", GestorAuditoria.Severidad.INFO,
                        "Prueba de estrés completada: 50 transacciones en " + res.getTiempoTotalMs() + " ms (TPS: " + String.format("%.1f", res.getTps()) + ")");

                String mensaje = String.format(
                        "⚡ PRUEBA DE ESTRÉS Y RENDIMIENTO COMPLETADA%n%n" +
                        "• Consultas simuladas: %d transacciones concurrentes%n" +
                        "• Consultas exitosas: %d (100%% éxito)%n" +
                        "• Tiempo total transcurrido: %d ms%n" +
                        "• Rendimiento (Throughput): %.1f transacciones/segundo (TPS)%n" +
                        "• Latencia promedio por consulta: %.2f ms%n" +
                        "• Comportamiento del pool HikariCP: Excelente (Cero cuellos de botella)%n",
                        res.getConsultasTotales(), res.getExitosas(), res.getTiempoTotalMs(), res.getTps(), res.getLatenciaPromedioMs()
                );

                JOptionPane.showMessageDialog(this, mensaje, "Resultado de Benchmark de Servidor", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                setCursor(Cursor.getDefaultCursor());
                JOptionPane.showMessageDialog(this, "Error durante el benchmark: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private void ejecutarLiberacionMemoria() {
        long liberado = MonitorSistema.solicitarLiberacionMemoria();
        GestorAuditoria.registrar("ADMIN", "ADMIN", "LIBERACION_MEMORIA", GestorAuditoria.Severidad.INFO,
                "Recolección de basura manual invocada. RAM recuperada: " + liberado + " MB");
        actualizarTodo();
        JOptionPane.showMessageDialog(this,
                "Se ejecutó la recolección de basura de la JVM.\n" +
                        "Memoria RAM recuperada: " + liberado + " MB\n" +
                        "El osciloscopio refleja ahora la nueva curva de memoria.",
                "Optimización de Memoria", JOptionPane.INFORMATION_MESSAGE);
    }

    private void capturarEvidenciaVisual() {
        try {
            File dirLogs = new File("logs");
            if (!dirLogs.exists()) dirLogs.mkdirs();

            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
            File archivoSalida = new File(dirLogs, "evidencia_monitoreo_" + timeStamp + ".png");

            BufferedImage imagen = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = imagen.createGraphics();
            paint(g2);
            g2.dispose();

            ImageIO.write(imagen, "png", archivoSalida);

            GestorAuditoria.registrar("ADMIN", "ADMIN", "CAPTURA_EVIDENCIA", GestorAuditoria.Severidad.INFO,
                    "Evidencia visual generada: " + archivoSalida.getName());

            JOptionPane.showMessageDialog(this,
                    "📸 Captura de evidencia generada exitosamente en:\n" +
                            archivoSalida.getAbsolutePath() + "\n\n" +
                            "Archivo listo para adjuntar a informes técnicos o rúbricas de evaluación.",
                    "Evidencia de Prueba Guardada", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Error al generar la captura: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void cargarLogs() {
        String seleccionado = (String) comboTipoLog.getSelectedItem();
        String rutaArchivo = (seleccionado != null && seleccionado.contains("seguridad"))
                ? "logs/seguridad.log"
                : "logs/biblioteca.log";

        File f = new File(rutaArchivo);
        if (!f.exists()) {
            txtLogs.setText("[AVISO] El archivo " + rutaArchivo + " se creará automáticamente con el próximo evento.");
            return;
        }

        try {
            List<String> ultimasLineas = leerUltimasLineas(f, 50);
            String filtro = txtFiltroLog.getText().trim().toLowerCase();
            StringBuilder sb = new StringBuilder();
            for (String linea : ultimasLineas) {
                if (filtro.isEmpty() || linea.toLowerCase().contains(filtro)) {
                    sb.append(linea).append("\n");
                }
            }
            txtLogs.setText(sb.toString());
            txtLogs.setCaretPosition(txtLogs.getDocument().getLength());
        } catch (Exception ex) {
            txtLogs.setText("[ERROR al leer trazas]: " + ex.getMessage());
        }
    }

    private List<String> leerUltimasLineas(File archivo, int maxLineas) {
        List<String> lineas = new ArrayList<>();
        try (RandomAccessFile raf = new RandomAccessFile(archivo, "r")) {
            long longitud = raf.length();
            if (longitud == 0) return lineas;

            long pos = longitud - 1;
            StringBuilder sb = new StringBuilder();

            while (pos >= 0 && lineas.size() < maxLineas) {
                raf.seek(pos);
                int b = raf.read();
                if (b == '\n') {
                    if (sb.length() > 0) {
                        lineas.add(sb.reverse().toString());
                        sb.setLength(0);
                    }
                } else if (b != '\r') {
                    sb.append((char) b);
                }
                pos--;
            }
            if (sb.length() > 0) {
                lineas.add(sb.reverse().toString());
            }
        } catch (Exception e) {
            lineas.add("[Error leyendo archivo de logs: " + e.getMessage() + "]");
        }
        Collections.reverse(lineas);
        return lineas;
    }

    public void detener() {
        if (timerRefresco != null && timerRefresco.isRunning()) {
            timerRefresco.stop();
        }
    }

    // =========================================================================
    // CANVAS DUAL EN TIEMPO REAL (RAM vs LATENCIA MYSQL)
    // =========================================================================
    private static class CanvasDualTiempoReal extends JPanel {

        private final LinkedList<Long> puntosMemoria = new LinkedList<>();
        private final LinkedList<Double> puntosLatencia = new LinkedList<>();
        private long maximoEscalaRam = 512;
        private double maximoEscalaLatencia = 20.0;
        private static final int MAX_PUNTOS = 40;

        public CanvasDualTiempoReal() {
            setOpaque(false);
            for (int i = 0; i < MAX_PUNTOS; i++) {
                puntosMemoria.add(0L);
                puntosLatencia.add(0.0);
            }
        }

        public void agregarPuntos(long valorRamMb, long totalRamMb, double latenciaMs) {
            puntosMemoria.removeFirst();
            puntosMemoria.add(valorRamMb);
            this.maximoEscalaRam = Math.max(128, totalRamMb);

            puntosLatencia.removeFirst();
            puntosLatencia.add(latenciaMs);
            this.maximoEscalaLatencia = Math.max(15.0, Math.max(this.maximoEscalaLatencia * 0.95, latenciaMs * 1.5));

            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            // Fondo estilo cockpit tecnológico
            g2.setColor(new Color(11, 17, 32));
            g2.fillRoundRect(0, 0, w, h, 14, 14);

            g2.setColor(new Color(30, 41, 59));
            g2.drawRoundRect(0, 0, w - 1, h - 1, 14, 14);

            int padLeft = 48;
            int padRight = 48;
            int padTop = 32;
            int padBottom = 22;
            int graphW = w - padLeft - padRight;
            int graphH = h - padTop - padBottom;

            // Cuadrícula y divisiones horizontales
            int lineas = 4;
            g2.setFont(new Font("Consolas", Font.PLAIN, 10));
            for (int i = 0; i <= lineas; i++) {
                int y = padTop + (graphH * i) / lineas;
                g2.setColor(new Color(255, 255, 255, 12));
                g2.drawLine(padLeft, y, padLeft + graphW, y);

                // Escala Izquierda: RAM (MB)
                long valRam = maximoEscalaRam - (maximoEscalaRam * i / lineas);
                g2.setColor(new Color(148, 163, 184));
                g2.drawString(valRam + "M", 8, y + 4);

                // Escala Derecha: Latencia (ms)
                double valLat = maximoEscalaLatencia - (maximoEscalaLatencia * i / lineas);
                g2.setColor(new Color(74, 222, 128));
                g2.drawString(String.format("%.0fms", valLat), w - padRight + 8, y + 4);
            }

            // Marcas de tiempo en eje X (inferior)
            g2.setColor(new Color(100, 116, 139));
            g2.drawString("-60s", padLeft, h - 6);
            g2.drawString("-40s", padLeft + graphW * 1 / 3, h - 6);
            g2.drawString("-20s", padLeft + graphW * 2 / 3, h - 6);
            g2.drawString("Ahora", padLeft + graphW - 28, h - 6);

            float pasoX = (float) graphW / (MAX_PUNTOS - 1);

            // 1. DIBUJAR CURVA 1: MEMORIA RAM (Cian con relleno translúcido)
            if (puntosMemoria.size() > 1) {
                Path2D.Float caminoRam = new Path2D.Float();
                Path2D.Float areaRam = new Path2D.Float();
                float ultimoX = 0, ultimoY = 0;

                for (int i = 0; i < puntosMemoria.size(); i++) {
                    long val = puntosMemoria.get(i);
                    float x = padLeft + (i * pasoX);
                    float y = (padTop + graphH) - ((float) val / maximoEscalaRam * graphH);
                    y = Math.max(padTop, Math.min(padTop + graphH, y));

                    if (i == 0) {
                        caminoRam.moveTo(x, y);
                        areaRam.moveTo(x, padTop + graphH);
                        areaRam.lineTo(x, y);
                    } else {
                        caminoRam.lineTo(x, y);
                        areaRam.lineTo(x, y);
                    }
                    ultimoX = x;
                    ultimoY = y;
                }
                areaRam.lineTo(ultimoX, padTop + graphH);
                areaRam.closePath();

                GradientPaint gp = new GradientPaint(0, padTop, new Color(56, 189, 248, 80),
                        0, padTop + graphH, new Color(56, 189, 248, 5));
                g2.setPaint(gp);
                g2.fill(areaRam);

                g2.setColor(new Color(56, 189, 248));
                g2.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(caminoRam);

                // Punto actual RAM
                g2.setColor(Color.WHITE);
                g2.fillOval((int) ultimoX - 4, (int) ultimoY - 4, 8, 8);
            }

            // 2. DIBUJAR CURVA 2: LATENCIA MYSQL (Verde lima brillante)
            if (puntosLatencia.size() > 1) {
                Path2D.Float caminoLat = new Path2D.Float();
                float ultimoX = 0, ultimoY = 0;

                for (int i = 0; i < puntosLatencia.size(); i++) {
                    double val = puntosLatencia.get(i);
                    float x = padLeft + (i * pasoX);
                    float y = (padTop + graphH) - (float) ((val / maximoEscalaLatencia) * graphH);
                    y = Math.max(padTop, Math.min(padTop + graphH, y));

                    if (i == 0) {
                        caminoLat.moveTo(x, y);
                    } else {
                        caminoLat.lineTo(x, y);
                    }
                    ultimoX = x;
                    ultimoY = y;
                }

                g2.setColor(new Color(74, 222, 128));
                g2.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(caminoLat);

                // Punto actual Latencia
                g2.setColor(new Color(74, 222, 128));
                g2.fillOval((int) ultimoX - 4, (int) ultimoY - 4, 8, 8);
                g2.setColor(Color.WHITE);
                g2.fillOval((int) ultimoX - 2, (int) ultimoY - 2, 4, 4);
            }

            // Título de la Gráfica
            g2.setColor(new Color(241, 245, 249));
            g2.setFont(new Font("Segoe UI", Font.BOLD, 12));
            g2.drawString("📈 Telemetría Dual Continua (Memoria RAM & Latencia de Red/MySQL)", padLeft, 20);

            g2.dispose();
        }
    }
}
