package streamflix;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Aplicacion web: ejecutar y abrir http://localhost:8080 */
public class Main {
    static Datos datos;
    static Modelo modelo;
    static Map<Modelo.Tipo, Validacion.Resultado> metricas;

    /** Perfiles de demostracion (el modelo aprende con los 200 usuarios). */
    static final String[] PERFILES = {"Ana", "Luis", "Carla", "Diego", "Sofia"};

    static String selector(int elegido) {
        StringBuilder s = new StringBuilder("<select name=u>");
        for (int i = 0; i < PERFILES.length; i++)
            s.append("<option value=" + (i + 1) + (i == elegido ? " selected>" : ">") + PERFILES[i] + "</option>");
        return s.append("</select>").toString();
    }

    /** Ilustracion propia en SVG segun el genero. */
    static String dibujo(Datos.Pelicula m) {
        String[] arte = {
            "<path d='M58 12 26 66h20l-8 42 38-58H54z'/>",
            "<circle cx='50' cy='60' r='36'/><g fill='#0006'><circle cx='38' cy='50' r='5'/><circle cx='62' cy='50' r='5'/><path d='M32 68q18 24 36 0z'/></g>",
            "<path d='M50 100C-6 62 14 18 50 44 86 18 106 62 50 100z'/>",
            "<path d='M64 14a44 44 0 1 0 24 70 36 36 0 0 1-24-70z'/><path d='M14 26l12 8 12-8-6 14H20zM60 46l9 6 9-6-5 11h-8z'/>",
            "<circle cx='50' cy='60' r='26'/><ellipse cx='50' cy='60' rx='48' ry='12' fill='none' stroke='#fff' stroke-width='5' transform='rotate(-20 50 60)'/>",
            "<path d='M50 14l13 30 33 3-25 22 8 33-29-18-29 18 8-33L4 47l33-3z'/>"};
        return "<svg viewBox='0 0 100 120' fill='#fff' opacity='.55'><g transform='rotate(" + (m.id % 5 * 6 - 12) + " 50 60)'>"
                + arte[m.genero] + "</g></svg>";
    }

    public static void main(String[] args) throws Exception {
        datos = Datos.generar();
        if (args.length > 0 && args[0].equals("--sql")) {
            Files.writeString(Path.of("sql/streamflix.sql"), datos.aSQL());
            return;
        }
        datos.cargarDesdeBD();
        modelo = new Modelo(datos, datos.vistas);
        metricas = Validacion.ejecutar(datos, 5);
        imprimir();
        if (args.length > 0 && args[0].equals("--consola")) return;
        String puerto = System.getenv("PORT");   // lo define el hosting en internet
        HttpServer s = HttpServer.create(puerto == null ? new InetSocketAddress("localhost", 8080)
                : new InetSocketAddress("0.0.0.0", Integer.parseInt(puerto)), 0);
        s.createContext("/", Main::inicio);
        s.createContext("/metricas", x -> enviar(x, pagina("Rendimiento", tablaMetricas())));
        s.createContext("/arbol", x -> enviar(x, pagina("Arbol de decision", "<pre>" + modelo.arbol() + "</pre>")));
        s.createContext("/encuesta", Main::encuesta);
        s.start();
        System.out.println("Datos desde: " + datos.origen + "\nAbre http://localhost:8080  (detener: boton rojo de Eclipse)");
    }

    static void imprimir() {
        System.out.println("Vistas: " + datos.vistas.size() + " | origen: " + datos.origen);
        for (Map.Entry<Modelo.Tipo, Validacion.Resultado> e : metricas.entrySet()) {
            Validacion.Resultado r = e.getValue();
            System.out.printf("%-13s RMSE %.3f exactitud %.1f%% precision %.1f%% recall %.1f%% satisf %.2f min %.1f ms %.4f%n",
                    e.getKey(), r.rmse, r.exactitud * 100, r.precision * 100, r.recall * 100, r.satisfaccion, r.minutos, r.ms);
        }
        for (int a = 0; a < ArbolDecision.NOMBRES.length; a++)
            System.out.printf("ganancia %s %.4f%n", ArbolDecision.NOMBRES[a], modelo.arbol().gananciaRaiz[a]);
        System.out.println(modelo.arbol());
    }

    static void inicio(HttpExchange x) throws IOException {
        Map<String, String> q = parametros(x.getRequestURI().getRawQuery());
        int u = numero(q.get("u"), 1, PERFILES.length) - 1;
        Modelo.Tipo t = Modelo.Tipo.HIBRIDO;
        for (Modelo.Tipo o : Modelo.Tipo.values()) if (o.name().equals(q.get("m"))) t = o;
        List<Integer> top = modelo.recomendar(t, u, 5);
        Datos.Pelicula d = datos.peliculas.get(top.get(0));
        StringBuilder h = new StringBuilder("<form class=barra>Perfil " + selector(u) + " Modelo <select name=m>");
        for (Modelo.Tipo o : Modelo.Tipo.values()) h.append("<option" + (o == t ? " selected" : "") + ">" + o + "</option>");
        h.append("</select> <button>Recomendar</button></form>");
        h.append("<section class='hero g" + d.genero + "'><small>TU MEJOR OPCION</small><h2>" + d.titulo + "</h2><p>" + Datos.GENEROS[d.genero]
                + " · " + d.anio + " · " + d.duracion + " min</p><b>" + String.format("%.1f", modelo.predecir(t, u, d.id)) + " / 5</b>" + dibujo(d) + "</section>");
        h.append("<h3>Tambien te puede gustar</h3><div class=fila>");
        for (int p : top.subList(1, top.size()))
            h.append(tarjeta(datos.peliculas.get(p), String.format("%.1f / 5", modelo.predecir(t, u, p))));
        h.append("</div><h3>Porque ya te gustaron</h3><div class=fila>");
        datos.vistas.stream().filter(v -> v.usuario == u && v.rating >= 4)
                .sorted((x1, x2) -> x2.rating - x1.rating).limit(4)
                .forEach(v -> h.append(tarjeta(datos.peliculas.get(v.pelicula), "Tu nota: " + v.rating)));
        enviar(x, pagina("Recomendaciones", h.append("</div>").toString()));
    }

    static String tarjeta(Datos.Pelicula m, String extra) {
        return "<div class=card><div class='poster g" + m.genero + "'>" + dibujo(m) + "<strong>" + m.titulo + "</strong></div><span>" + Datos.GENEROS[m.genero]
                + " · " + m.anio + "</span><em>" + extra + "</em></div>";
    }

    static String tablaMetricas() {
        StringBuilder h = new StringBuilder("<p>Validacion cruzada de 5 particiones con datos ficticios. POPULARIDAD representa el sistema actual. "
                + "Satisfaccion y minutos son una simulacion.</p><table><tr><th>Modelo<th>RMSE<th>Exactitud<th>Precision<th>Recall<th>Satisfaccion<th>Min. por pelicula</tr>");
        metricas.forEach((t, r) -> h.append(String.format("<tr><td>%s<td>%.3f<td>%.1f%%<td>%.1f%%<td>%.1f%%<td>%.2f<td>%.1f</tr>",
                t, r.rmse, r.exactitud * 100, r.precision * 100, r.recall * 100, r.satisfaccion, r.minutos)));
        return h.append("</table>").toString();
    }

    static void encuesta(HttpExchange x) throws IOException {
        String aviso = "";
        if (x.getRequestMethod().equals("POST")) {
            Map<String, String> q = parametros(new String(x.getRequestBody().readNBytes(2000), StandardCharsets.UTF_8));
            String c = q.getOrDefault("c", "");
            boolean ok = datos.guardarEncuesta(numero(q.get("u"), 1, PERFILES.length) - 1, numero(q.get("s"), 3, 5),
                    c.substring(0, Math.min(200, c.length())));
            aviso = "<p><b>" + (ok ? "Encuesta guardada." : "No se guardo: conecta MySQL.") + "</b></p>";
        }
        enviar(x, pagina("Encuesta de satisfaccion", aviso + "<form method=post>Perfil " + selector(0) + "<br><br>"
                + "Que tan satisfecho estas con las recomendaciones? (1 a 5) <input type=number name=s min=1 max=5 value=4><br><br>"
                + "Comentario <input name=c maxlength=200 size=50><br><br><button>Enviar</button></form>"));
    }

    static String pagina(String titulo, String cuerpo) {
        String[][] color = {{"#c0392b", "#4a1010"}, {"#f39c12", "#7a3b00"}, {"#2980b9", "#0d2d52"},
                {"#6c3483", "#14081f"}, {"#16a085", "#063a3a"}, {"#e84393", "#5b1747"}};
        StringBuilder css = new StringBuilder("*{box-sizing:border-box}body{margin:0;background:#0a1430;color:#eef2ff;font-family:'Segoe UI',Arial}"
                + "header{display:flex;gap:28px;align-items:center;padding:16px 6%;background:#0f1d45}header h1{margin:0 auto 0 0;font-size:24px;color:#5b9dff}"
                + "header a{color:#c9d6ff;text-decoration:none}header a:hover{color:#fff}main{max-width:1000px;margin:auto;padding:24px}"
                + "input,select{background:#14265a;color:#fff;border:1px solid #33498a;border-radius:8px;padding:9px}"
                + "button{background:#3b7cff;color:#fff;border:0;border-radius:8px;padding:10px 20px;cursor:pointer}"
                + ".barra{display:flex;gap:10px;align-items:center;flex-wrap:wrap}.hero{position:relative;margin-top:22px;padding:42px;border-radius:18px}"
                + ".hero h2{font-size:40px;margin:8px 0}.hero p{margin:0 0 16px}.hero b{background:#0008;padding:6px 14px;border-radius:20px}"
                + ".fila{display:grid;grid-template-columns:repeat(auto-fill,minmax(180px,1fr));gap:18px}.card{transition:.2s}.card:hover{transform:translateY(-6px)}"
                + ".poster{height:230px;border-radius:14px;display:flex;flex-direction:column;justify-content:space-between;padding:14px;font-size:20px}.poster svg{height:130px}.hero svg{position:absolute;right:40px;top:30px;height:170px}"
                + ".card span,.card em{display:block;margin-top:6px;font-size:13px;color:#9fb0e0}table{width:100%;border-collapse:collapse;background:#0f1d45}"
                + "td,th{padding:11px;border-bottom:1px solid #24386f;text-align:left}pre{background:#0f1d45;padding:20px;border-radius:12px;overflow:auto}"
                + "footer{text-align:center;font-size:12px;color:#6f82b8;padding:20px}");
        for (int i = 0; i < color.length; i++)
            css.append(".g" + i + "{background:linear-gradient(150deg," + color[i][0] + "," + color[i][1] + ")}");
        return "<!doctype html><html lang=es><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>StreamFlix - " + titulo + "</title><style>" + css + "</style><header><h1>StreamFlix IA</h1><a href=/>Inicio</a>"
                + "<a href=/metricas>Rendimiento</a><a href=/arbol>Arbol de decision</a><a href=/encuesta>Encuesta</a></header><main>"
                + cuerpo + "</main><footer>Datos: " + datos.origen + "</footer></html>";
    }

    static int numero(String s, int def, int max) {
        try { return Math.max(1, Math.min(max, Integer.parseInt(s))); } catch (NumberFormatException e) { return def; }
    }

    static Map<String, String> parametros(String q) {
        Map<String, String> m = new HashMap<>();
        if (q != null) for (String par : q.split("&")) {
            String[] k = par.split("=", 2);
            if (k.length == 2) m.put(k[0], URLDecoder.decode(k[1], StandardCharsets.UTF_8));
        }
        return m;
    }

    static void enviar(HttpExchange x, String html) throws IOException {
        byte[] b = html.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        x.sendResponseHeaders(200, b.length);
        try (OutputStream o = x.getResponseBody()) { o.write(b); }
    }
}
