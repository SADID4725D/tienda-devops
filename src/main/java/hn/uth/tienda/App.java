package hn.uth.tienda;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * API minima de una tienda, sin frameworks: solo Java 21 y el driver de PostgreSQL.
 *
 *   GET /           version, commit, contenedor que respondio y numero de visitas
 *   GET /productos  lista de productos con su precio con ISV
 *   GET /health     200 si la app (y la base de datos, si hay) estan bien
 *   GET /crash      apaga la app con error, para ver el reinicio automatico
 *
 * Si la variable DB_URL no existe, guarda las visitas en memoria.
 */
public class App {

    // Cambien este numero en el Acto 6 para publicar una version nueva.
    static final String VERSION = "1.1";

    static final String GIT_SHA = env("GIT_SHA", "local");
    static final String DB_URL = System.getenv("DB_URL");
    static final String DB_USER = env("DB_USER", "tienda");
    static final String DB_PASS = env("DB_PASS", "tienda123");
    static final AtomicInteger visitasEnMemoria = new AtomicInteger();

    public static void main(String[] args) throws Exception {
        if (DB_URL != null) {
            prepararBaseDeDatos();
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/", App::inicio);
        server.createContext("/productos", App::productos);
        server.createContext("/health", App::health);
        server.createContext("/crash", App::crash);
        server.start();
        System.out.println("Tienda v" + VERSION + " (commit " + commitCorto() + ") escuchando en el puerto 8080"
                + (DB_URL == null ? " | visitas en memoria" : " | base de datos " + DB_URL));
    }

    // ---------- Rutas ----------

    static void inicio(HttpExchange ex) throws IOException {
        if (!ex.getRequestURI().getPath().equals("/")) {
            responder(ex, 404, "{\"error\":\"no existe\"}");
            return;
        }
        try {
            int visitas = (DB_URL == null) ? visitasEnMemoria.incrementAndGet() : sumarVisitaEnBd();
            responder(ex, 200, "{"
                    + "\"app\":\"tienda\","
                    + "\"version\":\"" + VERSION + "\","
                    + "\"commit\":\"" + commitCorto() + "\","
                    + "\"host\":\"" + host() + "\","
                    + "\"db\":\"" + (DB_URL == null ? "memoria" : "postgres") + "\","
                    + "\"visitas\":" + visitas
                    + "}");
        } catch (SQLException e) {
            responder(ex, 503, "{\"error\":\"base de datos no disponible\"}");
        }
    }

    static void productos(HttpExchange ex) throws IOException {
        StringBuilder json = new StringBuilder("[");
        if (DB_URL == null) {
            agregarProducto(json, "Caf\u00e9 de Marcala 1 lb", new BigDecimal("180.00"));
            agregarProducto(json, "Baleada sencilla", new BigDecimal("25.00"));
            agregarProducto(json, "Horchata 500 ml", new BigDecimal("19.99"));
        } else {
            try (Connection c = conectar();
                 Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT nombre, precio FROM productos ORDER BY id")) {
                while (rs.next()) {
                    agregarProducto(json, rs.getString(1), rs.getBigDecimal(2));
                }
            } catch (SQLException e) {
                responder(ex, 503, "{\"error\":\"base de datos no disponible\"}");
                return;
            }
        }
        responder(ex, 200, json.append("]").toString());
    }

    static void health(HttpExchange ex) throws IOException {
        if (DB_URL != null) {
            try (Connection c = conectar()) {
                if (!c.isValid(2)) throw new SQLException("conexion invalida");
            } catch (SQLException e) {
                responder(ex, 503, "{\"status\":\"DOWN\"}");
                return;
            }
        }
        responder(ex, 200, "{\"status\":\"UP\"}");
    }

    static void crash(HttpExchange ex) throws IOException {
        responder(ex, 200, "{\"mensaje\":\"La app se va a caer a proposito\"}");
        System.out.println("Se pidio /crash: la app termina con codigo 1");
        new Thread(() -> {
            try { Thread.sleep(300); } catch (InterruptedException ignored) { }
            System.exit(1);
        }).start();
    }

    // ---------- Base de datos ----------

    static Connection conectar() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
    }

    /** Crea las tablas si no existen. Reintenta mientras PostgreSQL termina de arrancar. */
    static void prepararBaseDeDatos() throws InterruptedException {
        for (int intento = 1; intento <= 30; intento++) {
            try (Connection c = conectar(); Statement st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS visitas (id INT PRIMARY KEY, total INT NOT NULL)");
                st.execute("INSERT INTO visitas (id, total) VALUES (1, 0) ON CONFLICT (id) DO NOTHING");
                st.execute("CREATE TABLE IF NOT EXISTS productos ("
                        + "id SERIAL PRIMARY KEY, nombre TEXT NOT NULL, precio NUMERIC(10,2) NOT NULL)");
                try (ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM productos")) {
                    rs.next();
                    if (rs.getInt(1) == 0) {
                        st.execute("INSERT INTO productos (nombre, precio) VALUES "
                                + "('Caf\u00e9 de Marcala 1 lb', 180.00), "
                                + "('Baleada sencilla', 25.00), "
                                + "('Horchata 500 ml', 19.99)");
                    }
                }
                System.out.println("Base de datos lista");
                return;
            } catch (SQLException e) {
                System.out.println("Esperando a la base de datos (intento " + intento + "/30): " + e.getMessage());
                Thread.sleep(2000);
            }
        }
        System.out.println("No se pudo conectar a la base de datos");
        System.exit(1);
    }

    static int sumarVisitaEnBd() throws SQLException {
        try (Connection c = conectar();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE visitas SET total = total + 1 WHERE id = 1 RETURNING total");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    // ---------- Utilidades ----------

    static void agregarProducto(StringBuilder json, String nombre, BigDecimal precio) {
        if (json.length() > 1) json.append(",");
        json.append("{\"nombre\":\"").append(nombre.replace("\"", "\\\"")).append("\",")
            .append("\"precio\":").append(precio.toPlainString()).append(",")
            .append("\"precioConIsv\":").append(Precio.conIsv(precio).toPlainString()).append("}");
    }

    static void responder(HttpExchange ex, int codigo, String cuerpo) throws IOException {
        byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(codigo, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    static String commitCorto() {
        return GIT_SHA.length() > 7 ? GIT_SHA.substring(0, 7) : GIT_SHA;
    }

    static String host() {
        String h = System.getenv("HOSTNAME");
        if (h != null && !h.isBlank()) return h;
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (IOException e) {
            return "desconocido";
        }
    }

    static String env(String nombre, String porDefecto) {
        String v = System.getenv(nombre);
        return (v == null || v.isBlank()) ? porDefecto : v;
    }
}
