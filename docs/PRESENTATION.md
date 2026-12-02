# PRESENTATION — PRTE

Guion de demostración (< 5 min) y preparación de la defensa. Los resultados citados vienen de
`docs/EXPERIMENTS.md` (copia versionada en `docs/results/`). No se usan cifras que no estén
ahí.

## 0. Preparación (antes de presentar)

```sh
mvn clean package            # o: mvn clean verify (incluye los 127 tests, ~10 s)
```

- Equipo conectado a la corriente y con las aplicaciones pesadas cerradas.
- Abrir con anticipación los gráficos: `docs/results/speedup.png`, `imbalance.png` y
  `chunk_sweep.png`.
- El guion completo se ensayó el 2026-11-30 y los pasos nuevos (`env` y `sequential`) el
  2026-12-02: los comandos tardan ~10 s en total.
- Alias para abreviar: `J="java -jar target/prte-0.1.0-SNAPSHOT.jar"`.

**Si la demo corre en el equipo del profesor:**
- Necesita **Java 21** (`java -version`); el `.jar` se compila con `release 21` y no arranca en
  versiones anteriores. Maven no hace falta si se lleva el `.jar` ya compilado.
- Llevar en un pendrive `target/prte-0.1.0-SNAPSHOT.jar` junto con la carpeta `scenes/`
  (los comandos usan rutas relativas `scenes/...` y escriben en `output/images/`).
- Ejecutar primero `$J env` y usar como `--threads` el número de "Procesadores (JVM)" si es
  menor que 8. Las cifras de esta guía son de nuestro portátil (16 lógicos) y en otro equipo
  serán distintas: lo que se defiende es la diferencia entre estrategias.

**Reparto del código:** el profesor evalúa a cada integrante, así que **los dos** deben poder
explicar cualquier archivo del recorrido. En el guion, Carlos explica `RayTracer`,
`PoolScheduler` y `StaticScheduler`, y Débora `DynamicScheduler`, `ForkJoinScheduler` y
`ParallelConsistencyTest`. Ensayarlo también al revés.

## 1. Guion (≈ 5 min)

| Tiempo | Qué se muestra | Comando / material |
|---|---|---|
| 0:00–0:30 | Problema y pregunta de investigación. Idea clave: los píxeles son independientes, pero su **costo no es uniforme** | Diapositiva |
| 0:30–0:45 | **El programa se adapta al equipo:** detecta los procesadores disponibles y, si no se indica `--threads`, usa ese número | `$J env` → "Procesadores (JVM): 16" y la prueba de pool con 16 hilos distintos |
| 0:45–1:30 | El motor funciona: render secuencial y render paralelo idéntico | `$J render --scene scenes/basic.scene --width 1280 --height 720` y `$J bench --scene scenes/basic.scene --strategy static --threads 8 --reps 3 --verify` → "Verificacion: OK" |
| 1:30–2:30 | **Desbalance visible.** Escena `unbalanced` con estática por bloques: 3 workers hacen la mayor parte de los rayos. Con dinámica, el trabajo se reparte | `$J render --scene scenes/unbalanced.scene --width 1280 --height 720 --strategy static --threads 8 --tilemap output/images/u_static.png` y luego `--strategy dynamic ... --tilemap output/images/u_dynamic.png`. Mostrar la tabla "Por worker" y ambos mapas |
| 2:30–3:30 | **Secuencial frente a paralelo**, medido con calentamiento + repeticiones + mediana. Calcular el speedup en voz alta: secuencial / paralelo | `$J bench --scene scenes/unbalanced.scene --width 1280 --height 720 --strategy sequential` (**sin** `--threads`: el programa lo rechaza para `sequential`), luego `--strategy static --threads 8` y `--strategy dynamic --threads 8` |
| 3:30–5:00 | Resultados de la matriz completa y conclusiones | `speedup.png`, `imbalance.png`, `chunk_sweep.png` + sección 2 |

## 2. Mensajes clave (respaldados por EXPERIMENTS.md)

1. **Corrección primero.** Todas las estrategias producen imágenes idénticas bit a bit a la
   secuencial: 127 tests, más `--verify` en cada configuración de la matriz.
2. **Con carga uniforme la estrategia importa poco.** En balanced y stress (1280×720, p = 16),
   todas quedan entre 7,2× y 8,2×. Hasta 4 hilos el escalado es casi lineal en todas (E ≥ 0,92).
3. **Con carga heterogénea, el reparto estático contiguo fracasa.** En unbalanced, static-block
   logra 1,78× con 4 hilos y 5,44× con 16, frente a 3,97× y 8,11× de dynamic. El desbalance
   medido (2,1–2,3) lo explica: el render espera al worker de la franja cara.
4. **El problema es la contigüidad, no lo "estático".** La estática cíclica con chunk 1 queda a
   un 6 % de dynamic (63,9 frente a 60,2 ms).
5. **La coordinación es barata con este grano.** En dynamic, chunk 1 fue el mejor o empató; el
   overhead con 1 hilo no se pudo medir (±2 %).
6. **El techo de ~8× con 16 hilos viene del hardware**, no del reparto: el desbalance es ≈ 1,00
   en dynamic. La CPU tiene 6 núcleos P + 4 E, y los hilos 11–16 son hiperhilos.
7. **Hallazgo metodológico:** este portátil se vuelve ~7 veces más lento tras ~2,6 s de carga en
   todos los núcleos. Se investigó (GC, safepoints, JIT y heap quedaron descartados), se
   documentó, y los resultados se declaran como rendimiento de ráfaga.

Cifras de la demo en vivo (unbalanced, 1280×720, 8 hilos; ensayos del 2026-11-30 y 2026-12-02):
- **sequential:** mediana 488 ms en la matriz (497–502 ms en el ensayo del 2026-12-02).
- **static:** mediana 151–161 ms, desbalance 2,16–2,18; los 3 workers de la franja inferior
  hacen el 77 % de los rayos. Speedup ≈ 3,1–3,2×.
- **dynamic:** mediana 86–88 ms, desbalance 1,00. Speedup ≈ 5,5–5,8×.

Pueden variar ligeramente en cada ejecución: anotar las cifras del último ensayo antes de
presentar.

## 3. Preguntas técnicas previsibles

**¿Por qué Java y no C++/OpenMP?** Decisión del equipo (D-008). Las primitivas de
`java.util.concurrent` permiten implementar cada estrategia de forma explícita y visible en el
código, en lugar de con una directiva. El estudio compara estrategias entre sí en el mismo
entorno; no pretende competir en rendimiento absoluto con C++.

**¿Cómo garantizan que no hay condiciones de carrera?**
- Cada píxel tiene un único escritor (tiles disjuntos).
- `Scene` y `RayTracer` son inmutables, y cada worker tiene su propio `RenderStats`.
- La visibilidad la garantiza el *happens-before* de `invokeAll`/`Future.get()` y
  `ForkJoinPool.invoke`.
- Evidencia: 127 tests, entre ellos la comparación **bit a bit** de todas las estrategias × 6
  cantidades de hilos × varios chunks × 3 repeticiones, y `--verify` en cada configuración de la
  matriz a resolución completa.

**¿Por qué no `parallelStream()`?** Oculta el reparto, que es justamente el objeto de estudio,
usa el pool común y no permite fijar con precisión los hilos (D-010).

**¿Por qué calentamiento y una JVM por configuración?** Sin calentamiento se mide el intérprete
y el JIT. En la prueba en frío, 8 hilos resultaron más lentos que 4 (D-026). Una JVM por
configuración evita que el JIT y el heap de una prueba contaminen la siguiente.

**¿Por qué no escala linealmente hasta 16?**
- La CPU tiene 6 núcleos P (con HT) y 4 núcleos E: los hilos 11–16 son hiperhilos de núcleos ya
  ocupados.
- Los núcleos E son más lentos.
- La frecuencia turbo baja cuando hay más núcleos activos.
- Hay presión de memoria y GC (`Vec3` inmutable genera muchas asignaciones).

Ver la discusión en EXPERIMENTS §7.

**¿Qué es el desbalance y cómo se mide?** max(tiempo ocupado por worker) / media. Vale 1.0 con
balance perfecto. Cada worker mide su propio tiempo ocupado con `System.nanoTime()`.

**¿Qué pasa con ForkJoin y los hilos de compensación?** El pool puede activar hilos extra
cuando un worker se bloquea en `join` (D-024). Se observó en los tests y no afecta a la
corrección.

**¿Qué limitaciones tiene el estudio?** Ver EXPERIMENTS §8: una sola máquina, un portátil con
gestión térmica, escenas sintéticas, sin estructura de aceleración y sin antialiasing.

**¿Por qué en 1080p repitieron mediciones con una pausa?** Porque las primeras salieron con
speedup ≈ 1. Se descartaron GC, safepoints, heap y JIT, y se confirmó que la causa es la
duración de la carga en todos los núcleos: el equipo se vuelve unas 7 veces más lento tras unos
2,6 s. Las series originales no se borraron: constan como reemplazadas (D-028).
