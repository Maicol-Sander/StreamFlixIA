# StreamFlix IA - Sistema de recomendación de películas

Trabajo final PIAD-428 (SENATI) - Maicol Sander Flores Otazú.
Java + MySQL: filtrado colaborativo, análisis de contenido, modelo híbrido, árbol de decisión ID3 recursivo y validación cruzada. Datos 100 % ficticios.

## Cómo ejecutar (Eclipse)
1. Inicia MySQL en XAMPP. En http://localhost/phpmyadmin > Importar, carga `sql/streamflix.sql`.
2. Eclipse: File > Import > General > Existing Projects into Workspace > elige esta carpeta.
3. Descarga MySQL Connector/J (Platform Independent) de https://dev.mysql.com/downloads/connector/j/ y descomprímelo.
4. Clic derecho en el proyecto > Build Path > Add External Archives > elige el `.jar`.
5. Clic derecho en `Main.java` > Run As > Java Application.
6. Abre http://localhost:8080

Usuario por defecto `root` sin clave. Para cambiarlo: Run Configurations > Arguments > VM arguments: `-Ddb.user=... -Ddb.pass=...`.
Si la página dice "memoria (MySQL no conectado)", revisa los pasos 1 a 4.

## Resultados (validación cruzada, 5 particiones)
| Modelo | RMSE | Exactitud | Precisión | Recall |
|---|---|---|---|---|
| Popularidad (actual) | 1.018 | 67.3 % | 53.0 % | 9.6 % |
| Colaborativo | 0.916 | 73.2 % | 64.8 % | 38.8 % |
| Contenido | 0.869 | 74.8 % | 75.3 % | 34.4 % |
| Híbrido | 0.863 | 75.4 % | 76.2 % | 35.7 % |
| Árbol de decisión | 1.147 | 77.5 % | 71.2 % | 52.1 % |

![Arquitectura](docs/arquitectura.png)
