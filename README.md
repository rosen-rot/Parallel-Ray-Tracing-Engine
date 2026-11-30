# PRTE — Parallel Ray Tracing Engine

Motor de Ray Tracing propio, escrito en Java, para comparar experimentalmente la ejecución
secuencial con distintas estrategias de planificación paralela: estática (bloques y cíclica),
dinámica, guided y work stealing. Proyecto universitario de Computación Paralela y Distribuida.

**Resultado principal** (detalle en [`docs/EXPERIMENTS.md`](docs/EXPERIMENTS.md)):
- Con carga uniforme, todas las estrategias logran 7,2–8,2× con 16 hilos.
- Con carga heterogénea, el reparto estático por bloques contiguos cae a 5,44× (1,78× con 4
  hilos), mientras que el dinámico mantiene 8,11×.

## Requisitos

- JDK 21 (probado con OpenJDK 21.0.13, Microsoft)
- Apache Maven ≥ 3.9 (probado con 3.9.16)
- Python 3 + matplotlib (solo para `scripts/run_benchmarks.py`)

## Compilar y probar

```sh
mvn clean verify          # compila, ejecuta los 127 tests y genera target/prte-0.1.0-SNAPSHOT.jar
```

## Uso

```sh
J="java -jar target/prte-0.1.0-SNAPSHOT.jar"

# Render único → PNG (más el mapa de qué worker renderizó cada tile)
$J render --scene scenes/basic.scene --width 1280 --height 720
$J render --scene scenes/unbalanced.scene --width 1280 --height 720 \
          --strategy static --threads 8 --tilemap output/images/tiles.png

# Benchmark: 3 de calentamiento + 5 medidas, comparación bit a bit y fila en CSV
$J bench --scene scenes/stress.scene --width 1280 --height 720 \
         --strategy dynamic --threads 16 --chunk 1 --verify --csv output/benchmarks/r.csv

# Verificación de entorno y ayuda
$J env --threads 4
$J help
```

| Estrategia (`--strategy`) | Mecanismo | `--chunk` |
|---|---|---|
| `sequential` | Un hilo (referencia T_s) | — |
| `static` | `ThreadPoolExecutor`; tiles asignados antes de empezar | sin valor: bloques contiguos; con valor: cíclico |
| `dynamic` | Contador `AtomicInteger` compartido | tiles por reserva (defecto 1) |
| `guided` | CAS con chunk decreciente | chunk mínimo (defecto 1) |
| `forkjoin` | `ForkJoinPool` propio, work stealing | tiles por tarea hoja (defecto 1) |

Escenas en `scenes/`: `basic` (demo), `balanced`, `unbalanced` y `stress`. El formato está
documentado en `prte.io.SceneLoader`.

## Experimentos

```sh
python scripts/run_benchmarks.py --quick      # prueba rápida (~30 s)
python scripts/run_benchmarks.py              # E1–E3 completos (~12 min); salida en output/benchmarks/
```

Cada configuración corre en una JVM nueva. El script calcula speedup, eficiencia, overhead y
desbalance, y genera tablas y gráficos. Los resultados de la ejecución final están en
[`docs/results/`](docs/results/).

> En equipos portátiles, la carga sostenida en todos los núcleos puede reducir mucho la
> frecuencia. Ver `docs/EXPERIMENTS.md` §6 y la opción `--cooldown-ms`.

## Documentación

| Archivo | Contenido |
|---|---|
| [`CLAUDE.md`](CLAUDE.md) | Memoria operativa y reglas del proyecto |
| [`docs/PROJECT_PLAN.md`](docs/PROJECT_PLAN.md) | Alcance y fases |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Paquetes, contratos y modelo de concurrencia |
| [`docs/DECISIONS.md`](docs/DECISIONS.md) | Registro de decisiones (D-001 a D-029) |
| [`docs/EXPERIMENTS.md`](docs/EXPERIMENTS.md) | Metodología, resultados y análisis |
| [`docs/PRESENTATION.md`](docs/PRESENTATION.md) | Guion de demostración y preguntas de la defensa |
| [`docs/DEVLOG.md`](docs/DEVLOG.md) | Bitácora |
