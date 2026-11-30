# PRESENTATION — PRTE

Guion de demostración (< 5 min) y preparación de la defensa. Los resultados citados vienen de
`docs/EXPERIMENTS.md` (ejecución `output/benchmarks/run-final`). No se usan cifras que no estén
ahí.

## 0. Preparación (antes de presentar)

```sh
mvn clean package            # o: mvn clean verify (incluye los 127 tests, ~10 s)
```

- Equipo conectado a la corriente y con las aplicaciones pesadas cerradas.
- Abrir con anticipación los gráficos: `output/benchmarks/run-final/speedup.png`,
  `imbalance.png` y `chunk_sweep.png`.
- Alias para abreviar: `J="java -jar target/prte-0.1.0-SNAPSHOT.jar"`.

## 1. Guion (≈ 4 min 30 s)

| Tiempo | Qué se muestra | Comando / material |
|---|---|---|
| 0:00–0:30 | Problema y pregunta de investigación. Idea clave: los píxeles son independientes, pero su **costo no es uniforme** | Diapositiva |
| 0:30–1:15 | El motor funciona: render secuencial y render paralelo idéntico | `$J render --scene scenes/basic.scene --width 1280 --height 720` y `$J bench --scene scenes/basic.scene --strategy static --threads 8 --reps 3 --verify` → "Verificacion: OK" |
| 1:15–2:30 | **Desbalance visible.** Escena `unbalanced` con estática por bloques: 3 workers hacen la mayor parte de los rayos. Con dinámica, el trabajo se reparte | `$J render --scene scenes/unbalanced.scene --width 1280 --height 720 --strategy static --threads 8 --tilemap output/images/u_static.png` y luego `--strategy dynamic ... --tilemap output/images/u_dynamic.png`. Mostrar la tabla "Por worker" y ambos mapas |
| 2:30–3:15 | Medición correcta: calentamiento + repeticiones + mediana | `$J bench --scene scenes/unbalanced.scene --width 1280 --height 720 --strategy static --threads 8` frente a `--strategy dynamic` (comparar mediana y desbalance) |
| 3:15–4:30 | Resultados de la matriz completa y conclusiones | `speedup.png`, `imbalance.png`, `chunk_sweep.png` + sección 2 |

## 2. Mensajes clave (respaldados por EXPERIMENTS.md)

Se completan con los resultados de la ejecución final. Ver `EXPERIMENTS.md` §7.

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

Ver la discusión en EXPERIMENTS.

**¿Qué es el desbalance y cómo se mide?** max(tiempo ocupado por worker) / media. Vale 1.0 con
balance perfecto. Cada worker mide su propio tiempo ocupado con `System.nanoTime()`.

**¿Qué pasa con ForkJoin y los hilos de compensación?** El pool puede activar hilos extra
cuando un worker se bloquea en `join` (D-024). Se observó en los tests y no afecta a la
corrección.

**¿Qué limitaciones tiene el estudio?** Ver EXPERIMENTS §8: una sola máquina, un portátil con
gestión térmica, escenas sintéticas, sin estructura de aceleración y sin antialiasing.
