package streamflix;

import java.util.*;

/** Filtrado colaborativo, analisis de contenido, hibrido y popularidad (sistema actual). */
public class Modelo {
    public enum Tipo { POPULARIDAD, COLABORATIVO, CONTENIDO, HIBRIDO, ARBOL }
    private static final int VECINOS = 30;

    private final Datos d;
    private final int nu = Datos.N_USUARIOS, np = Datos.N_PELICULAS;
    final double[][] r = new double[nu][np];          // 0 = no vista
    private final double[] mediaU = new double[nu], mediaP = new double[np];
    private final double[][] sim = new double[nu][nu];
    private final double[][] afinidad = new double[nu][Datos.GENEROS.length];
    private ArbolDecision arbol;

    public Modelo(Datos datos, List<Datos.Vista> entrenamiento) {
        d = datos;
        for (Datos.Vista v : entrenamiento) r[v.usuario][v.pelicula] = v.rating;
        double[] sumaP = new double[np];
        int[] nP = new int[np];
        double total = 0;
        for (Datos.Vista v : entrenamiento) { sumaP[v.pelicula] += v.rating; nP[v.pelicula]++; total += v.rating; }
        double global = total / entrenamiento.size();
        for (int p = 0; p < np; p++) mediaP[p] = (sumaP[p] + 5 * global) / (nP[p] + 5);
        for (int u = 0; u < nu; u++) {
            double s = 0; int n = 0;
            double[] sg = new double[Datos.GENEROS.length]; int[] ng = new int[Datos.GENEROS.length];
            for (int p = 0; p < np; p++) if (r[u][p] > 0) {
                s += r[u][p]; n++;
                int g = d.peliculas.get(p).genero;
                sg[g] += r[u][p]; ng[g]++;
            }
            mediaU[u] = n == 0 ? global : s / n;
            for (int g = 0; g < sg.length; g++) afinidad[u][g] = (sg[g] + mediaU[u]) / (ng[g] + 1);
        }
        for (int a = 0; a < nu; a++)
            for (int b = a + 1; b < nu; b++) sim[a][b] = sim[b][a] = similitud(a, b);
        List<ArbolDecision.Ejemplo> ejemplos = new ArrayList<>();
        for (Datos.Vista v : entrenamiento)
            ejemplos.add(new ArbolDecision.Ejemplo(atributos(v.usuario, v.pelicula, v.rating), v.rating >= 4));
        arbol = new ArbolDecision(ejemplos);
    }

    /** Correlacion de Pearson sobre peliculas vistas por ambos. */
    private double similitud(int a, int b) {
        double num = 0, da = 0, db = 0; int n = 0;
        for (int p = 0; p < np; p++) if (r[a][p] > 0 && r[b][p] > 0) {
            double x = r[a][p] - mediaU[a], y = r[b][p] - mediaU[b];
            num += x * y; da += x * x; db += y * y; n++;
        }
        if (n < 3 || da == 0 || db == 0) return 0;
        return num / Math.sqrt(da * db) * Math.min(1.0, n / 10.0);
    }

    private double colaborativo(int u, int p) {
        List<Integer> cand = new ArrayList<>();
        for (int o = 0; o < nu; o++) if (o != u && r[o][p] > 0 && sim[u][o] > 0) cand.add(o);
        cand.sort((x, y) -> Double.compare(sim[u][y], sim[u][x]));
        double num = 0, den = 0;
        for (int i = 0; i < Math.min(VECINOS, cand.size()); i++) {
            int o = cand.get(i);
            num += sim[u][o] * (r[o][p] - mediaU[o]); den += sim[u][o];
        }
        return den == 0 ? mediaU[u] : mediaU[u] + num / den;
    }

    /** La propia calificacion se excluye al entrenar para que el arbol no "vea la respuesta". */
    private String[] atributos(int u, int p, double propia) {
        int g = d.peliculas.get(p).genero;
        double suma = 0; int n = 0;
        for (int q = 0; q < np; q++) if (r[u][q] > 0 && d.peliculas.get(q).genero == g) { suma += r[u][q]; n++; }
        if (propia > 0) { suma -= propia; n--; }
        double af = (suma + mediaU[u]) / (n + 1);
        Datos.Pelicula pel = d.peliculas.get(p);
        return new String[]{
            af >= 3.6 ? "alta" : af >= 2.6 ? "media" : "baja",
            mediaP[p] >= 3.3 ? "alta" : mediaP[p] >= 2.8 ? "media" : "baja",
            pel.anio >= 2015 ? "nueva" : "clasica",
            pel.duracion >= 120 ? "larga" : "corta"};
    }

    /** Calificacion estimada de 1 a 5 (ARBOL devuelve probabilidad de gustar llevada a esa escala). */
    public double predecir(Tipo t, int u, int p) {
        double v;
        switch (t) {
            case POPULARIDAD: v = mediaP[p]; break;
            case COLABORATIVO: v = colaborativo(u, p); break;
            case CONTENIDO: v = 0.7 * afinidad[u][d.peliculas.get(p).genero] + 0.3 * mediaP[p]; break;
            case ARBOL: v = 1 + 4 * arbol.probabilidad(atributos(u, p, 0)); break;
            default: v = 0.5 * colaborativo(u, p) + 0.5 * predecir(Tipo.CONTENIDO, u, p);
        }
        return Math.max(1, Math.min(5, v));
    }

    public boolean gustara(Tipo t, int u, int p) {
        if (t == Tipo.ARBOL) return arbol.probabilidad(atributos(u, p, 0)) >= 0.5;
        return predecir(t, u, p) >= 3.5;
    }

    public List<Integer> recomendar(Tipo t, int u, int cuantas) {
        double[] puntaje = new double[np];
        List<Integer> libres = new ArrayList<>();
        for (int p = 0; p < np; p++) if (r[u][p] == 0) { libres.add(p); puntaje[p] = predecir(t, u, p); }
        libres.sort((x, y) -> Double.compare(puntaje[y], puntaje[x]));
        return libres.subList(0, Math.min(cuantas, libres.size()));
    }

    public ArbolDecision arbol() { return arbol; }
}
