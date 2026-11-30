# ARCHITECTURE — PRTE

Arquitectura vigente (Java 21 + Maven). Reemplaza el diseño C++ / OpenMP de la v1.0 (ver D-008,
D-011). Describe el código implementado. Las decisiones que lo justifican están en `DECISIONS.md`.

## 1. Vista lógica

```
app (CLI)          → configuración: escena, resolución, estrategia, hilos, chunk; comandos render/bench/env
   │
   ├── io           → SceneLoader (.scene → Scene) · PngWriter (ImageBuffer → PNG)
   │
   ├── benchmark    → BenchmarkRunner (calentamiento + repeticiones) · Statistics · CsvExporter
   │      │
   ├── scheduler    → RenderScheduler: Sequential · Static · Dynamic · Guided · ForkJoin
   │      │            decide QUÉ worker renderiza QUÉ tile y CUÁNDO (único paquete concurrente)
   │      ▼
   ├── renderer     → RayTracer.renderTile(tile, buffer, stats) · TileGrid · Tile · RenderStats · TileMap
   │      │            sin concurrencia: cálculo puro por píxel
   │      ▼
   └── core         → Vec3 · Ray · Camera · Sphere · Material · Light · Scene · HitRecord · ImageBuffer
```

**Dependencias permitidas:** `app → todos`; `benchmark → scheduler, renderer, core`;
`scheduler → renderer, core`; `renderer → core`; `io → core`. `core` no depende de nadie.

**Regla fundamental (D-011):** `core` y `renderer` no importan `java.util.concurrent`, no usan
`Thread` ni `synchronized`, y no conocen la estrategia de ejecución. Se verifica con una búsqueda
en las fuentes (ver DEVLOG).

## 2. Estructura del repositorio

```
PRTE/
├── CLAUDE.md · README.md · pom.xml · .gitignore · .gitattributes
├── docs/        PROJECT_PLAN · ARCHITECTURE · DECISIONS · DEVLOG · EXPERIMENTS · PRESENTATION
├── src/main/java/prte/
│   ├── app/        Main · CliOptions · EnvironmentCheck
│   ├── core/       Vec3 · Ray · Camera · Material · Sphere · Light · HitRecord · Scene · ImageBuffer
│   ├── io/         SceneLoader · PngWriter
│   ├── renderer/   RayTracer · Tile · TileGrid · RenderStats · TileMap
│   ├── scheduler/  RenderScheduler · RenderResult · SequentialScheduler · PoolScheduler
│   │               StaticScheduler · DynamicScheduler · GuidedScheduler · ForkJoinScheduler
│   └── benchmark/  BenchmarkRunner · Statistics · CsvExporter
├── src/test/java/prte/
│   ├── app/        EnvironmentCheckTest · CliOptionsTest
│   ├── benchmark/  BenchmarkTest
│   ├── core/       Vec3Test · IntersectionTest
│   ├── io/         SceneLoaderTest · PngWriterTest
│   ├── renderer/   RenderingTest
│   └── scheduler/  ParallelConsistencyTest · SchedulerCoverageTest
├── scenes/      basic · balanced · unbalanced · stress (.scene)
├── scripts/     run_benchmarks.py
└── output/      images/ · benchmarks/   (generados, ignorados por Git)
```

Paquete raíz `prte`; coordenadas Maven `prte:prte` (D-018).

Clases agregadas respecto del diseño inicial, cada una con su justificación:
- `Light`: D-019.
- `PoolScheduler`, base común de las estrategias con pool fijo: D-022.
- `TileMap`, visualización: D-023.

`WorkerStats` no existe como clase propia: el tiempo ocupado por worker vive en `RenderStats` y el
dueño de cada tile en `RenderResult.tileOwner` (D-023).

**Build (`pom.xml`):** `maven.compiler.release=21`, `-Xlint:all`; JUnit 5.11.4 (BOM); Surefire
3.5.2 con `-ea` y `java.awt.headless=true`; JAR ejecutable con `Main-Class: prte.app.Main`.

## 3. Responsabilidades

| Paquete | Responsabilidad |
|---|---|
| `core` | Matemática vectorial, geometría, cámara, materiales, escena (inmutable una vez cargada), buffer RGB |
| `renderer` | Trazado de rayos de un tile, partición en tiles, contadores por worker, mapa de tiles |
| `scheduler` | Estrategias de ejecución. Único paquete que usa concurrencia |
| `io` | Lectura de escenas y escritura PNG (`ImageIO`, headless). Fuera del tiempo medido |
| `benchmark` | Calentamiento, repeticiones, estadísticos, exportación CSV |
| `app` | Parseo de argumentos y orquestación (`render`, `bench`, `env`, `help`) |

## 4. Contratos principales

```java
// renderer — sin concurrencia; inmutable y compartible entre hilos
public final class RayTracer {
    public RayTracer(Scene scene, int maxDepth);
    public void renderTile(Tile tile, ImageBuffer out, RenderStats stats); // escribe solo píxeles del tile
    public Vec3 trace(Ray ray, RenderStats stats);                        // usado en tests
}

// scheduler
public interface RenderScheduler extends AutoCloseable {
    String name();                 // "sequential", "static-block", "static-cyclic", "dynamic", "guided", "forkjoin"
    int threads();
    RenderResult render(RayTracer tracer, TileGrid grid, ImageBuffer out);
    default void close() {}        // las estrategias con pool lo liberan aquí
}
public record RenderResult(String strategy, int threads, long renderNanos,
                           List<RenderStats> workerStats,   // tiles, píxeles, rayos, busyNanos por worker
                           int[] tileOwner) {               // worker que renderizó cada tile
    RenderStats totals();
    double imbalance();            // max(busy) / media(busy)
}
```

**Modelo de sombreado (D-019):** ambiente + difuso Lambert + especular Blinn-Phong por cada luz
puntual no ocluida (sombras duras) + reflexión especular recursiva:
`color = local·(1−r) + r·trace(reflejado)` hasta `maxDepth` rebotes. Offset `1e-4` a lo largo de
la normal contra el auto-sombreado. `StrictMath.pow` en el especular (D-014). El buffer guarda RGB
lineal sin acotar; el recorte y la gamma 2.2 solo se aplican en `PngWriter`.

**Formato `.scene`:** una directiva posicional por línea (`camera`, `background`, `ambient`,
`material`, `sphere`, `light`). La referencia completa está en el Javadoc de
`prte.io.SceneLoader`.

**Términos:**
- `Tile`: rectángulo `[x0, x1) × [y0, y1)` con índice, en orden por filas, 16×16 por defecto.
- `chunk`: tiles por asignación (estática cíclica y dinámica), chunk mínimo (guided) o tiles por
  tarea hoja (forkjoin).

## 5. Modelo de concurrencia

Todas las estrategias con pool fijo (estática, dinámica y guided) heredan de `PoolScheduler`. Este
crea un `ThreadPoolExecutor` de *p* hilos daemon con `prestartAllCoreThreads()` (los hilos ya
existen antes de medir) y, en cada render, lanza *p* workers que ejecutan **el mismo bucle**:

```java
for (int i = it.next(); i >= 0; i = it.next()) { tracer.renderTile(grid.tile(i), out, stats); tileOwner[i] = w; }
```

Cada estrategia solo define su `TileIterator` (`plan(tileCount)`), es decir, **cómo obtiene un
worker su siguiente tile**:

| Estrategia | `TileIterator` | Sincronización durante el render |
|---|---|---|
| Secuencial | (sin pool) bucle en el hilo llamador | Ninguna |
| Estática por bloques | Rango contiguo `[w·n/p, (w+1)·n/p)` precalculado | Ninguna (solo la barrera final) |
| Estática cíclica | Chunks de `c` tiles; chunk `k` → worker `k mod p`, precalculado | Ninguna |
| Dinámica | `start = next.getAndAdd(c)` sobre un `AtomicInteger` compartido | 1 operación atómica por chunk |
| Guided | Bucle CAS; tamaño `max(c, ceil(restantes/p))` | 1 CAS (o reintentos) por chunk |
| Work stealing | `ForkJoinPool(p)` propio; `RecursiveAction` divide el rango a la mitad hasta ≤ `c` tiles | Deques por worker y robo |

**Garantías de corrección:**
- Cada píxel y cada entrada de `tileOwner` tienen un único escritor (tiles disjuntos).
- La visibilidad en el hilo llamador la garantiza el *happens-before* de `invokeAll` +
  `Future.get()` (pool fijo) o `ForkJoinPool.invoke` (work stealing). No hay `volatile` por píxel.
- `Scene` y `RayTracer` son inmutables durante el render.
- `RenderStats` es un objeto por worker. En ForkJoin se asocia a cada hilo en un
  `ConcurrentHashMap` (una búsqueda por tarea hoja, no por píxel).
- ForkJoin puede registrar **más** hilos que *p*, por los hilos de compensación al bloquearse en
  `join` (D-024).
- El pool se crea antes de medir, se reutiliza entre repeticiones y se cierra con `shutdown()` +
  `awaitTermination()`. Los hilos de `ForkJoinPool` se crean bajo demanda: los cubre el
  calentamiento.

## 6. Flujo de ejecución

`render`: carga la escena → crea el planificador → un único render medido → escribe el PNG y, si
se pide, el mapa de tiles (`--tilemap`). Imprime el detalle por worker.

`bench` (D-026): carga la escena → crea el planificador (fuera de la medición) → `BenchmarkRunner`:
K renders de calentamiento descartados y N medidos con `System.nanoTime()`, reutilizando el
buffer → estadísticos (mediana, media, desviación, mín., máx.), desbalance → `--verify` compara
la imagen final con un render secuencial (fuera de la medición) → `--csv` agrega una fila.

`scripts/run_benchmarks.py`: una JVM nueva por configuración (`-Xms1g -Xmx1g -XX:+UseG1GC`) →
`raw.csv` → speedup, eficiencia y overhead respecto del secuencial de la misma escena y resolución
→ `summary.csv`, `summary.md` y gráficos PNG.

## 7. Pruebas

| Test | Verifica |
|---|---|
| `Vec3Test` | Operaciones vectoriales, producto cruz, normalización, reflexión |
| `IntersectionTest` | Rayo-esfera: impacto, fallo, tangente, origen interior, esfera detrás, rango `t`; impacto más cercano y oclusión en `Scene` |
| `RenderingTest` | Sombreado analítico, fondo, sombra, espejo y `maxDepth=0`, cobertura de `TileGrid`, determinismo, conteo de trabajo, `TileMap` |
| `SceneLoaderTest` | Escena válida, valores por defecto, errores con número de línea, carga de `basic.scene` |
| `PngWriterTest` | Recorte y gamma, PNG legible con dimensiones y colores correctos |
| `CliOptionsTest` | Comandos, estrategias, chunks efectivos, opciones de `bench` y errores |
| `BenchmarkTest` | Estadísticos (n par/impar), runner con calentamiento/repeticiones, formato CSV |
| `ParallelConsistencyTest` | static-block, static-cyclic (4 chunks), dynamic (3), guided (2), forkjoin (2) × hilos {1, 2, 3, 4, 8, 16} × 3 repeticiones: buffer **idéntico bit a bit** al secuencial, mismos conteos de rayos, `tileOwner` coherente; más hilos que tiles |
| `SchedulerCoverageTest` | Particiones estáticas (cobertura exacta, contigüidad, balance ±1, round-robin), secuencia guided, argumentos inválidos, reutilización y cierre del pool |

Los tests se ejecutan con aserciones habilitadas (`-ea`).
