# PROJECT_PLAN — PRTE

Planificación, alcance y fases. Versión 2.0 (2026-11-30): plan adaptado a Java 21 (D-008).
La versión 1.0 (C++17 / OpenMP / CMake) queda reemplazada. Su historial está en `DECISIONS.md`.

## 1. Problema y objetivo

El trazado de rayos es computacionalmente costoso, pero cada píxel puede calcularse de forma
independiente. Se busca estudiar cómo distribuir ese trabajo entre hilos de un procesador
multinúcleo, y cómo influyen la estrategia de planificación, el número de hilos, el tamaño de chunk
y la heterogeneidad de la carga.

**Pregunta de investigación:** ¿En qué medida las estrategias de planificación estática y dinámica
mejoran el rendimiento de un motor de Ray Tracing, considerando distintas cargas de trabajo y
cantidades de hilos?

## 2. Niveles de alcance

| Nivel | Funcionalidad | Prioridad |
|---|---|---|
| MVP | Ray Tracer secuencial funcional | Obligatorio |
| Paralelo | Planificación estática y dinámica explícitas | Obligatorio |
| Experimental | Benchmark, métricas, trabajo por hilo, escenas heterogéneas | Obligatorio |
| Extendido | Work stealing (`ForkJoinPool`), guided manual, mapa de tiles | Opcional |
| Avanzado | Vector API (SIMD, incubadora), JMH, variantes de cola | Opcional |

## 3. Algoritmo de renderizado (sin cambios funcionales)

Cámara virtual, rayos primarios por píxel, esferas, intersecciones, iluminación difusa, sombras,
reflexiones (con profundidad máxima configurable) y materiales con distintas propiedades. Es una
implementación propia y comprensible, no un motor comercial.

## 4. Estrategias de ejecución

| Estrategia | Mecanismo Java | Prioridad |
|---|---|---|
| A. Secuencial | Bucle sobre todos los tiles en el hilo que llama | Obligatoria |
| B. Estática | `ExecutorService` de *p* hilos. Los tiles se reparten **antes** de ejecutar (por bloques contiguos o cíclico con chunk). Cada worker recibe su lista fija | Obligatoria |
| C. Dinámica | *p* workers comparten un `AtomicInteger` con el siguiente índice de tile. Cada uno toma `chunk` tiles con `getAndAdd` hasta agotarlos. (Variante con `BlockingQueue`: no implementada, D-027) | Obligatoria |
| D. Work stealing | `ForkJoinPool(p)` propio con `RecursiveAction` que divide rangos de tiles hasta un umbral | Extensión experimental |
| E. Guided | Variante dinámica con chunk decreciente (`max(min, ceil(restantes / p))`) calculado con CAS | Opcional (implementada) |

Ninguna estrategia puede apoyarse en `parallelStream()` ni en `ForkJoinPool.commonPool()` (D-010).

No se asume que una estrategia sea superior. En escenas homogéneas, la estática puede ganar por su
menor coordinación. Para estudiar el balanceo se usan escenas heterogéneas.

## 5. Fases

Cada fase debe terminar con una versión funcional y validada antes de continuar.

### Fase 0 — Preparación del entorno ✅ (completada 2026-11-30)
- ~~Resolver Maven~~: instalado Maven 3.9.16 (2026-11-30, D-017).
- `git init`, `.gitignore`, `README.md`.
- `pom.xml`: Java 21 (`maven.compiler.release=21`), JUnit 5, Surefire, plugin para JAR ejecutable.
- Estructura de paquetes de `ARCHITECTURE.md`.

**Aceptación:** `mvn verify` pasa, y un programa de prueba imprime `availableProcessors()` y ejecuta
tareas en un `ExecutorService` de tamaño configurable.

### Fase 1 — Motor secuencial ✅ (completada 2026-11-30)
- `Vec3`, `Ray`, `Camera`, `Sphere` (intersección), `Material`, `Light`, `Scene`, `HitRecord`.
- Iluminación difusa, sombras y reflexiones.
- `ImageBuffer` y exportación PNG (`ImageIO`), además de un parser de `.scene`.
- `RayTracer.renderTile(...)`, `TileGrid`, interfaz `RenderScheduler` y `SequentialScheduler`
  (adelantados desde la Fase 2, D-020).
- Tests: `IntersectionTest`, `RenderingTest` (y otros, ver ARCHITECTURE §7).

**Aceptación:** renderizar `basic.scene` correctamente sin paralelismo, con tests de intersección
pasando.

### Fase 2 — Planificación estática ✅ (completada 2026-11-30)
- `StaticScheduler` (bloques contiguos y cíclico con chunk) sobre `PoolScheduler` (D-022).
- Pool creado fuera del tiempo medido y cerrado correctamente (`shutdown` / `awaitTermination`).
- `ParallelConsistencyTest`: buffer idéntico al secuencial.

**Aceptación:** imagen idéntica bit a bit a la secuencial y mejora de tiempo medible en cargas
suficientemente grandes.

### Fase 3 — Planificación dinámica ✅ (completada 2026-11-30)
- `DynamicScheduler` con `AtomicInteger` y chunk configurable.
- Escenas `balanced`, `unbalanced` y `stress`.
- Comparación inicial entre estática y dinámica.

**Aceptación:** ambas estrategias son correctas y se observan diferencias según la escena.

### Fase 4 — Sistema de benchmarking ✅ (completada 2026-11-30)
- `BenchmarkRunner`: calentamiento descartado + ≥ 5 repeticiones medidas con `System.nanoTime()`.
- Media, mediana, desviación estándar, speedup, eficiencia, throughput, overhead.
- CSV en `output/benchmarks/`, con metadatos de JVM y hardware.
- `scripts/run_benchmarks.py`: una JVM nueva por configuración.
- Tiempo de render separado de la carga de escena y de la escritura PNG.

**Aceptación:** informe reproducible que compara todas las modalidades (metodología en
`EXPERIMENTS.md`).

### Fase 5 — Balanceo de carga y extensiones ✅ (completada 2026-11-30)
- Barrido de tamaños de chunk (E2). El tamaño de tile se mantuvo en 16×16 (no se barrió).
- Métricas por worker (tiles, píxeles, rayos, tiempo ocupado) y factor de desbalance: implementadas en la Fase 3 (D-023).
- Work stealing (`ForkJoinScheduler`) y guided: implementados junto con la Fase 3.
- Identificar el overhead de planificación y los cuellos de botella.

**Aceptación:** explicar experimentalmente cuándo conviene cada estrategia → `EXPERIMENTS.md` §7.

### Fase 6 — Visualización y demostración ✅ (completada 2026-11-30)
- CLI con selección de escena, estrategia, hilos, chunk y resolución.
- PNG del render y, si el tiempo lo permite, PNG del mapa de tiles coloreado por worker.
- Tablas y gráficos generados con Python a partir de los CSV.
- Crear `docs/PRESENTATION.md`.

**Aceptación:** demo completa en menos de 5 minutos → guion ensayado (~6 s de comandos), `PRESENTATION.md`.

### Fase 7 — Validación y defensa ✅ (completada 2026-11-30)
- Todas las pruebas (incluidas las repeticiones de los tests de consistencia).
- Benchmarks repetidos y limitaciones documentadas.
- Build desde un clon limpio (`mvn clean verify`).
- Presentación y preguntas técnicas.

**Aceptación:** proyecto reproducible, documentado y defendible → build y tests desde un clon limpio, consistencia repetida, resultados versionados (`docs/results/`).

## 6. Matriz de experimentación (resumen)

| Dimensión | Valores |
|---|---|
| Escenas | balanced, unbalanced, stress (`basic` solo para pruebas y demo) |
| Estrategias | secuencial, estática, dinámica, work stealing (+ guided opcional) |
| Hilos | 1, 2, 4, 8, 10, 16 (máquina de desarrollo: 10 núcleos / 16 lógicos) |
| Chunk (tiles por asignación) | 1, 4, 8, 16, 32 |
| Resoluciones | 640×480, 1280×720, 1920×1080 |
| Repeticiones | ≥ 5 medidas por configuración, tras el calentamiento |

Se ejecutaron los cortes E1–E4 (no la matriz cartesiana completa); ver `EXPERIMENTS.md` §4.

## 7. Riesgos

| Riesgo | Mitigación |
|---|---|
| JIT / GC distorsionan las mediciones | Calentamiento, heap fijo, JVM por configuración, reportar mediana y desviación |
| Carga demasiado uniforme para ver el beneficio dinámico | Escenas con profundidad de reflexión y densidad de objetos distintas por región |
| CPU híbrida (núcleos P/E) | Documentarla. Es una fuente legítima de desbalance para el reparto estático y se analiza, no se oculta |
| Diferencias numéricas entre estrategias | Cálculo por píxel independiente del hilo, RNG por píxel, `StrictMath` si hay trascendentales |
| Build dependiente de la instalación local de Maven | Fijar versiones de plugins en `pom.xml`; documentar la versión de Maven en README |
| Extensiones que retrasan el MVP | Plan: empezar las extensiones después de la Fase 4. Real: guided y work stealing se implementaron junto con la Fase 3 porque compartían la base `PoolScheduler`, sin retrasar lo obligatorio |
| Reducción de frecuencia del portátil bajo carga sostenida (materializado) | Investigado y documentado (D-028): pausa entre repeticiones, exclusión de series inestables, resultados declarados como rendimiento de ráfaga |
