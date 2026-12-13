package streamflix;

import java.util.*;

/** Arbol de decision ID3 construido y recorrido con recursividad. */
public class ArbolDecision {
    public static final String[] NOMBRES = {"afinidadGenero", "valoracionPelicula", "estreno", "duracion"};
    private static final int PROFUNDIDAD_MAX = 4, MINIMO = 25;

    public static class Ejemplo {
        final String[] x; final boolean gusta;
        public Ejemplo(String[] x, boolean gusta) { this.x = x; this.gusta = gusta; }
    }

    private static class Nodo {
        double prob; int atributo = -1, total;
        final Map<String, Nodo> hijos = new TreeMap<>();
    }

    private final Nodo raiz;
    public final double[] gananciaRaiz = new double[NOMBRES.length];

    public ArbolDecision(List<Ejemplo> datos) {
        for (int a = 0; a < NOMBRES.length; a++) gananciaRaiz[a] = ganancia(datos, a);
        raiz = construir(datos, new boolean[NOMBRES.length], 0);
    }

    private static double entropia(List<Ejemplo> e) {
        if (e.isEmpty()) return 0;
        double p = e.stream().filter(x -> x.gusta).count() / (double) e.size();
        if (p == 0 || p == 1) return 0;
        return -(p * Math.log(p) + (1 - p) * Math.log(1 - p)) / Math.log(2);
    }

    private static Map<String, List<Ejemplo>> partir(List<Ejemplo> e, int a) {
        Map<String, List<Ejemplo>> m = new TreeMap<>();
        for (Ejemplo x : e) m.computeIfAbsent(x.x[a], k -> new ArrayList<>()).add(x);
        return m;
    }

    private static double ganancia(List<Ejemplo> e, int a) {
        double g = entropia(e);
        for (List<Ejemplo> parte : partir(e, a).values()) g -= parte.size() / (double) e.size() * entropia(parte);
        return g;
    }

    private Nodo construir(List<Ejemplo> e, boolean[] usados, int nivel) {
        Nodo n = new Nodo();
        n.total = e.size();
        n.prob = (e.stream().filter(x -> x.gusta).count() + 1.0) / (e.size() + 2.0);
        if (nivel >= PROFUNDIDAD_MAX || e.size() < MINIMO || entropia(e) == 0) return n;   // caso base
        int mejor = -1; double g = 0.001;
        for (int a = 0; a < NOMBRES.length; a++)
            if (!usados[a] && ganancia(e, a) > g) { g = ganancia(e, a); mejor = a; }
        if (mejor < 0) return n;
        n.atributo = mejor;
        usados[mejor] = true;
        for (Map.Entry<String, List<Ejemplo>> h : partir(e, mejor).entrySet())
            n.hijos.put(h.getKey(), construir(h.getValue(), usados, nivel + 1));            // llamada recursiva
        usados[mejor] = false;
        return n;
    }

    public double probabilidad(String[] x) { return bajar(raiz, x); }

    private double bajar(Nodo n, String[] x) {
        if (n.atributo < 0) return n.prob;
        Nodo h = n.hijos.get(x[n.atributo]);
        return h == null ? n.prob : bajar(h, x);
    }

    @Override
    public String toString() {
        StringBuilder s = new StringBuilder();
        dibujar(raiz, "", s);
        return s.toString();
    }

    private void dibujar(Nodo n, String sangria, StringBuilder s) {
        if (n.atributo < 0) return;
        for (Map.Entry<String, Nodo> h : n.hijos.entrySet()) {
            Nodo k = h.getValue();
            s.append(sangria).append(NOMBRES[n.atributo]).append(" = ").append(h.getKey());
            if (k.atributo < 0) s.append(String.format(" -> %s (%.0f%%, %d casos)", k.prob >= 0.5 ? "RECOMENDAR" : "no", k.prob * 100, k.total));
            s.append('\n');
            dibujar(k, sangria + "    ", s);
        }
    }
}
