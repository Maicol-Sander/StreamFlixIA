package streamflix;

import java.sql.*;
import java.util.*;

/** Datos ficticios (semilla fija) y acceso a MySQL/MariaDB. */
public class Datos {
    public static final String[] GENEROS = {"Accion", "Comedia", "Drama", "Terror", "Ciencia ficcion", "Animacion"};
    public static final int N_USUARIOS = 200, N_PELICULAS = 60;

    public static class Pelicula {
        public final int id, genero, anio, duracion;
        public final String titulo;
        public Pelicula(int id, String titulo, int genero, int anio, int duracion) {
            this.id = id; this.titulo = titulo; this.genero = genero; this.anio = anio; this.duracion = duracion;
        }
    }

    public static class Vista {
        public final int usuario, pelicula, rating, minutos;
        public Vista(int u, int p, int r, int m) { usuario = u; pelicula = p; rating = r; minutos = m; }
    }

    public final List<Pelicula> peliculas = new ArrayList<>();
    public final List<Vista> vistas = new ArrayList<>();
    /** Gusto real simulado de cada usuario por cada pelicula (solo para evaluar la simulacion). */
    public final double[][] gustoReal = new double[N_USUARIOS][N_PELICULAS];
    public String origen = "ficticios en memoria (sin conexion a MySQL)";
    private String urlActiva;

    public static Datos generar() {
        Datos d = new Datos();
        Random r = new Random(42);
        String[] a = {"Sombra", "Ultimo", "Codigo", "Misterio", "Regreso", "Ciudad", "Sueno", "Guardian", "Noche", "Viaje"};
        String[] b = {"del Norte", "Perdido", "de Cristal", "Infinito", "Secreto", "de Fuego"};
        double[] calidad = new double[N_PELICULAS];
        for (int i = 0; i < N_PELICULAS; i++) {
            d.peliculas.add(new Pelicula(i, a[i % 10] + " " + b[i / 10], r.nextInt(GENEROS.length),
                    1995 + r.nextInt(31), 80 + r.nextInt(75)));
            calidad[i] = r.nextGaussian() * 0.45;
        }
        for (int u = 0; u < N_USUARIOS; u++) {
            double[] pref = new double[GENEROS.length];
            for (int g = 0; g < pref.length; g++) pref[g] = r.nextDouble() * 2 - 1;
            for (int p = 0; p < N_PELICULAS; p++) {
                double v = 3 + 1.4 * pref[d.peliculas.get(p).genero] + calidad[p] + r.nextGaussian() * 0.35;
                d.gustoReal[u][p] = Math.max(1, Math.min(5, v));
            }
            List<Integer> orden = new ArrayList<>();
            for (int p = 0; p < N_PELICULAS; p++) orden.add(p);
            Collections.shuffle(orden, r);
            int cuantas = 18 + r.nextInt(13);
            for (int k = 0; k < cuantas; k++) {
                int p = orden.get(k);
                int nota = (int) Math.round(Math.max(1, Math.min(5, d.gustoReal[u][p] + r.nextGaussian() * 0.5)));
                int min = (int) (d.peliculas.get(p).duracion * Math.min(1, 0.2 * nota + r.nextDouble() * 0.1));
                d.vistas.add(new Vista(u, p, nota, min));
            }
        }
        d.vistas.sort(Comparator.<Vista>comparingInt(v -> v.usuario).thenComparingInt(v -> v.pelicula));
        return d;
    }

    private static Connection abrir(String url) throws SQLException {
        String usuario = System.getProperty("db.user", "root");
        String clave = System.getProperty("db.pass", "");
        return DriverManager.getConnection(url, usuario, clave);
    }

    /** Reemplaza los datos en memoria por los de la base streamflix, si esta disponible. */
    public void cargarDesdeBD() {
        String host = System.getProperty("db.host", "localhost:3306");
        for (String tipo : new String[]{"mysql", "mariadb"}) {
            String url = "jdbc:" + tipo + "://" + host + "/streamflix";
            try (Connection c = abrir(url); Statement s = c.createStatement()) {
                List<Pelicula> ps = new ArrayList<>();
                List<Vista> vs = new ArrayList<>();
                try (ResultSet q = s.executeQuery("SELECT id,titulo,genero,anio,duracion FROM pelicula ORDER BY id")) {
                    while (q.next()) ps.add(new Pelicula(q.getInt(1), q.getString(2),
                            Arrays.asList(GENEROS).indexOf(q.getString(3)), q.getInt(4), q.getInt(5)));
                }
                try (ResultSet q = s.executeQuery("SELECT usuario_id,pelicula_id,calificacion,minutos FROM vista")) {
                    while (q.next()) vs.add(new Vista(q.getInt(1), q.getInt(2), q.getInt(3), q.getInt(4)));
                }
                peliculas.clear(); peliculas.addAll(ps);
                vistas.clear(); vistas.addAll(vs);
                origen = "base de datos MySQL";
                urlActiva = url;
                return;
            } catch (SQLException e) {
                System.out.println("Sin conexion (" + tipo + "): " + e.getMessage());
            }
        }
    }

    public boolean guardarEncuesta(int usuario, int puntaje, String comentario) {
        if (urlActiva == null) return false;
        try (Connection c = abrir(urlActiva);
             PreparedStatement p = c.prepareStatement("INSERT INTO encuesta(usuario_id,satisfaccion,comentario) VALUES(?,?,?)")) {
            p.setInt(1, usuario); p.setInt(2, puntaje); p.setString(3, comentario);
            return p.executeUpdate() == 1;
        } catch (SQLException e) {
            System.out.println("No se guardo la encuesta: " + e.getMessage());
            return false;
        }
    }

    /** Genera el script SQL con los datos ficticios. */
    public String aSQL() {
        StringBuilder s = new StringBuilder("DROP DATABASE IF EXISTS streamflix;\nCREATE DATABASE streamflix;\nUSE streamflix;\n"
            + "CREATE TABLE usuario(id INT PRIMARY KEY, nombre VARCHAR(40) NOT NULL);\n"
            + "CREATE TABLE pelicula(id INT PRIMARY KEY, titulo VARCHAR(80) NOT NULL, genero VARCHAR(30), anio INT, duracion INT);\n"
            + "CREATE TABLE vista(usuario_id INT, pelicula_id INT, calificacion INT CHECK (calificacion BETWEEN 1 AND 5), minutos INT,\n"
            + " PRIMARY KEY(usuario_id,pelicula_id), FOREIGN KEY(usuario_id) REFERENCES usuario(id), FOREIGN KEY(pelicula_id) REFERENCES pelicula(id));\n"
            + "CREATE TABLE encuesta(id INT AUTO_INCREMENT PRIMARY KEY, usuario_id INT, satisfaccion INT, comentario VARCHAR(200),\n"
            + " fecha TIMESTAMP DEFAULT CURRENT_TIMESTAMP, FOREIGN KEY(usuario_id) REFERENCES usuario(id));\n");
        for (int u = 0; u < N_USUARIOS; u++) s.append("INSERT INTO usuario VALUES(" + u + ",'Usuario " + (u + 1) + "');\n");
        for (Pelicula p : peliculas) s.append("INSERT INTO pelicula VALUES(" + p.id + ",'" + p.titulo + "','" + GENEROS[p.genero] + "'," + p.anio + "," + p.duracion + ");\n");
        for (Vista v : vistas) s.append("INSERT INTO vista VALUES(" + v.usuario + "," + v.pelicula + "," + v.rating + "," + v.minutos + ");\n");
        return s.toString();
    }
}
