# ARCHITECTURE — PRTE

Arquitectura vigente (Java 21 + Maven). Reemplaza el diseño C++ / OpenMP de la v1.0 (ver D-008,
D-011). Este documento describe el diseño objetivo; aún no hay código implementado.

## 1. Vista lógica

```
app (CLI)          → configuración: escena, resolución, estrategia, hilos, chunk
   │
   ├── io           → SceneLoader (.scene → Scene) · PngWriter (ImageBuffer → PNG)
   │
   ├── scheduler    → RenderScheduler: Sequential · Static · Dynamic · ForkJoin · (Guided)
   │      │            decide QUÉ worker renderiza QUÉ tile y CUÁNDO
   │      ▼
   ├── renderer     → RayTracer.renderTile(tile, buffer, stats) · TileGrid · Tile
   │      │            sin concurrencia: cálculo puro por píxel
   │      ▼
   ├── core         → Vec3 · Ray · Camera · Sphere · Material · Scene · HitRecord · ImageBuffer
   │
   └── benchmark    → BenchmarkRunner · Statistics · WorkerStats · CsvExporter
```

**Dependencias permitidas:** `app → io, scheduler, renderer, benchmark, core`;
`scheduler → renderer, core`; `renderer → core`; `io → core`; `benchmark → scheduler, core`.
`core` no depende de nadie.

**Regla fundamental:** `core` y `renderer` no importan `java.util.concurrent`, no usan `Thread` ni
`synchronized`, y no conocen la estrategia de ejecución. Se verifica revisando los imports (opcional:
un test de arquitectura que inspeccione las fuentes).

## 2. Estructura del repositorio

```
PRTE/
├── CLAUDE.md
├── README.md
├── pom.xml
├── .gitignore
├── docs/
│   ├── PROJECT_PLAN.md · ARCHITECTURE.md · DECISIONS.md
│   ├── DEVLOG.md · EXPERIMENTS.md · PRESENTATION.md (Fase 6)
├── src/
│   ├── main/java/prte/
│   │   ├── app/        Main.java · CliOptions.java · EnvironmentCheck.java (diagnóstico, Fase 0)
│   │   ├── core/       Vec3 · Ray · Camera · Material · Sphere · Light · HitRecord · Scene · ImageBuffer
│   │   ├── io/         SceneLoader · PngWriter
│   │   ├── renderer/   RayTracer · Tile · TileGrid · RenderStats
│   │   ├── scheduler/  RenderScheduler · RenderResult · SequentialScheduler · StaticScheduler
│   │   │               DynamicScheduler · ForkJoinScheduler (ext.) · GuidedScheduler (opc.)
│   │   └── benchmark/  BenchmarkRunner · Statistics · WorkerStats · CsvExporter
│   └── test/java/prte/
│       ├── app/        EnvironmentCheckTest · CliOptionsTest
│       ├── core/       Vec3Test · IntersectionTest
│       ├── io/         SceneLoaderTest · PngWriterTest
│       ├── renderer/   RenderingTest
│       └── scheduler/  ParallelConsistencyTest · SchedulerCoverageTest   (Fase 2)
├── scenes/      basic.scene · balanced.scene · unbalanced.scene · stress.scene
├── output/      images/ · benchmarks/   (generados, ignorados por Git)
└── scripts/     run_benchmarks.py
```

Paquete raíz `prte`; coordenadas Maven `prte:prte` (D-018). No crear clases fuera de esta lista
sin justificarlo.

**Estado de implementación (2026-11-30, Fase 1):** implementados `app` (Main, CliOptions,
EnvironmentCheck), `core` completo, `io` completo, `renderer` completo, y en `scheduler` la
interfaz `RenderScheduler`, `RenderResult` y `SequentialScheduler`. Pendiente: Static, Dynamic,
ForkJoin y Guided, además del paquete `benchmark`. `EnvironmentCheck` usa `ExecutorService`, lo
cual está permitido en `app`; la restricción de concurrencia aplica a `core` y `renderer`.

**Build (`pom.xml`):** `maven.compiler.release=21`, `-Xlint:all`; JUnit 5.11.4 (BOM); Surefire
3.5.2 con `-ea` y `java.awt.headless=true`; JAR ejecutable con `Main-Class: prte.app.Main`.
Versiones de plugins fijadas explícitamente.

## 3. Responsabilidades

| Paquete | Responsabilidad |
|---|---|
| `core` | Matemática vectorial, geometría, cámara, materiales, escena (inmutable una vez cargada), buffer RGB |
| `renderer` | Trazado de rayos de un tile: rayo primario → intersección → sombreado (difuso, sombra, reflexión recursiva con profundidad máxima). Partición de la imagen en tiles |
| `scheduler` | Estrategias de ejecución. Único paquete que usa concurrencia |
| `io` | Lectura de escenas y escritura PNG (`ImageIO`, headless). Fuera del tiempo medido |
| `benchmark` | Repeticiones, calentamiento, estadísticas, métricas por worker, CSV |
| `app` | Parseo de argumentos y orquestación |

## 4. Contratos principales (implementados en la Fase 1)

```java
// renderer — sin concurrencia; inmutable y compartible entre hilos
public final class RayTracer {
    public RayTracer(Scene scene, int maxDepth);
    public void renderTile(Tile tile, ImageBuffer out, RenderStats stats); // escribe solo píxeles del tile
    public Vec3 trace(Ray ray, RenderStats stats);                        // usado en tests
}

// scheduler
public interface RenderScheduler extends AutoCloseable {
    String name();
    int threads();
    RenderResult render(RayTracer tracer, TileGrid grid, ImageBuffer out);
    default void close() {}  // las estrategias con pool lo liberan aquí
}
public record RenderResult(String strategy, int threads, long renderNanos, List<RenderStats> workerStats);
```

**Modelo de sombreado (D-019):** ambiente + difuso Lambert + especular Blinn-Phong por cada luz
puntual no ocluida (sombras duras) + reflexión especular recursiva:
`color = local·(1−r) + r·trace(reflejado)` hasta `maxDepth` rebotes. Offset `1e-4` a lo largo de
la normal contra el auto-sombreado. `StrictMath.pow` para el especular (D-014). El buffer guarda
RGB lineal sin acotar; el recorte y la gamma 2.2 se aplican solo en `PngWriter`.

**Formato `.scene`:** una directiva posicional por línea (`camera`, `background`, `ambient`,
`material`, `sphere`, `light`); referencia completa en el Javadoc de `prte.io.SceneLoader`. Los
errores indican archivo y línea.

**CLI:** `prte env [--threads N]` · `prte render --scene F [--width --height --depth --tile --out]`
· `prte help`. Valores por defecto: 640×480, profundidad 5, tile 16.

- `Tile`: rectángulo de píxeles `[x0, x1) × [y0, y1)` con índice. Los tiles de un `TileGrid` son
  disjuntos, cubren toda la imagen y van en orden por filas. Tamaño por defecto: 16×16 (a revisar
  experimentalmente en la Fase 5).
- `chunk`: número de tiles que un worker obtiene por asignación (estática cíclica, dinámica).
- `RenderStats` / `WorkerStats`: un objeto por worker, escrito solo por ese worker (tiles, píxeles,
  rayos, tiempo ocupado y, opcionalmente, qué worker renderizó cada tile). Se agregan tras la
  sincronización final.

## 5. Modelo de concurrencia

| Estrategia | Implementación | Sincronización |
|---|---|---|
| Secuencial | Bucle en el hilo llamador | Ninguna |
| Estática | `Executors.newFixedThreadPool(p)`. Lista de tiles por worker calculada antes de enviar (bloques contiguos o cíclico con chunk). `invokeAll` de *p* `Callable` | Solo la barrera final (`Future.get`) |
| Dinámica | *p* `Callable` sobre un pool fijo. `AtomicInteger next` compartido; `start = next.getAndAdd(chunk)` hasta superar el total | Un CAS por chunk. Variante opcional con `BlockingQueue` |
| Work stealing (ext.) | `new ForkJoinPool(p)` (nunca `commonPool`). `RecursiveAction` divide rangos de tiles hasta un umbral | Deques por worker del propio `ForkJoinPool` |
| Guided (opc.) | Como la dinámica, con chunk decreciente calculado mediante bucle CAS | CAS por asignación |

**Garantías de corrección:**
- Cada píxel tiene un único escritor (tiles disjuntos). `ImageBuffer` es un arreglo primitivo
  (`float[]` o `int[]`), sin bloqueo.
- La visibilidad del buffer al hilo principal la garantiza la relación *happens-before* de
  `Future.get()` / `invokeAll` / `ForkJoinPool.invoke`. No se requiere `volatile` por píxel.
- `Scene` y `RayTracer` son de solo lectura durante el render.
- Sin `Random` compartido. Si hay muestreo, se usa un RNG determinista sembrado con `(x, y)`.
- Contadores por worker en objetos separados, para evitar contención y false sharing.
- El pool se crea antes del tiempo medido, se reutiliza entre repeticiones de la misma
  configuración y se cierra con `shutdown()` + `awaitTermination()`.

## 6. Flujo de ejecución

1. `app` parsea los argumentos → `SceneLoader` carga la escena (no medido).
2. Se construyen `RayTracer`, `TileGrid`, `ImageBuffer` y el `RenderScheduler` (creación del pool:
   no medida).
3. `BenchmarkRunner`: calentamiento (descartado) → N repeticiones de `scheduler.render(...)`
   cronometradas con `System.nanoTime()`.
4. Estadísticas + `WorkerStats` → `CsvExporter`.
5. `PngWriter` escribe la imagen y, opcionalmente, el mapa de tiles (no medido).

## 7. Pruebas

| Test | Verifica |
|---|---|
| `Vec3Test` | Operaciones vectoriales, producto cruz, normalización, reflexión |
| `IntersectionTest` | Rayo-esfera: impacto, fallo, tangente, origen interior, esfera detrás, rango `t`; impacto más cercano y oclusión en `Scene` |
| `RenderingTest` | Sombreado analítico frontal, fondo, sombra (solo ambiente), espejo perfecto y `maxDepth=0`, cobertura de `TileGrid`, determinismo del render secuencial y conteo de trabajo |
| `SceneLoaderTest` | Escena válida, valores por defecto, errores con número de línea, carga de `scenes/basic.scene` |
| `PngWriterTest` | Recorte y gamma, PNG legible con dimensiones y colores correctos |
| `CliOptionsTest` | Parseo de comandos, opciones y errores |
| `ParallelConsistencyTest` | Toda estrategia × hilos {1, 2, 4, 8, 16} × chunks produce un buffer idéntico al secuencial. Se repite varias veces para exponer carreras intermitentes |
| `SchedulerCoverageTest` | Cada tile se renderiza exactamente una vez (contador por tile) |

Los tests se ejecutan con aserciones habilitadas (`-ea`, por defecto en Surefire).
