package streamflix;

import java.util.*;

/** Validacion cruzada de 5 particiones. */
public class Validacion {
    public static class Resultado {
        public double rmse, exactitud, precision, recall, satisfaccion, minutos, ms;
    }

    public static Map<Modelo.Tipo, Resultado> ejecutar(Datos d, int k) {
        Map<Modelo.Tipo, Resultado> res = new LinkedHashMap<>();
        for (Modelo.Tipo t : Modelo.Tipo.values()) res.put(t, new Resultado());
        List<Datos.Vista> mezcla = new ArrayList<>(d.vistas);
        Collections.shuffle(mezcla, new Random(7));
        for (int f = 0; f < k; f++) {
            List<Datos.Vista> train = new ArrayList<>(), test = new ArrayList<>();
            for (int i = 0; i < mezcla.size(); i++) (i % k == f ? test : train).add(mezcla.get(i));
            Modelo m = new Modelo(d, train);
            for (Modelo.Tipo t : Modelo.Tipo.values()) {
                Resultado x = res.get(t);
                double se = 0; int ok = 0, vp = 0, fp = 0, fn = 0;
                long inicio = System.nanoTime();
                for (Datos.Vista v : test) {
                    double e = m.predecir(t, v.usuario, v.pelicula) - v.rating;
                    se += e * e;
                    boolean si = m.gustara(t, v.usuario, v.pelicula), real = v.rating >= 4;
                    if (si == real) ok++;
                    if (si && real) vp++;
                    if (si && !real) fp++;
                    if (!si && real) fn++;
                }
                x.ms += (System.nanoTime() - inicio) / 1e6 / test.size() / k;
                x.rmse += Math.sqrt(se / test.size()) / k;
                x.exactitud += ok / (double) test.size() / k;
                x.precision += (vp + fp == 0 ? 0 : vp / (double) (vp + fp)) / k;
                x.recall += (vp + fn == 0 ? 0 : vp / (double) (vp + fn)) / k;
                // Simulacion: gusto real y minutos esperados de las 5 recomendadas
                double s = 0, min = 0; int n = 0;
                for (int u = 0; u < Datos.N_USUARIOS; u++)
                    for (int p : m.recomendar(t, u, 5)) {
                        double g = d.gustoReal[u][p];
                        s += g; min += d.peliculas.get(p).duracion * Math.min(1, 0.2 * g + 0.05); n++;
                    }
                x.satisfaccion += s / n / k;
                x.minutos += min / n / k;
            }
        }
        return res;
    }
}
