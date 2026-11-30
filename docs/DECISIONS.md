# DECISIONS — PRTE

Registro de decisiones. Las decisiones reemplazadas **no se borran**: se marcan como
`Reemplazada` y se indica cuál las sustituye.

Estados: `Vigente` · `Reemplazada` · `Propuesta` (a validar durante la implementación).

> D-001 a D-007 se registraron de forma retroactiva el 2026-11-30, a partir del plan inicial v1.0
> (C++), que no tenía un registro de decisiones propio.

---

## Historial del plan v1.0 (C++)

### D-001 — Ray Tracing como dominio del proyecto
- **Estado:** Vigente.
- **Decisión:** estudiar paralelismo sobre un Ray Tracer propio (esferas, difuso, sombras,
  reflexiones, materiales).
- **Motivo:** el trabajo por píxel es independiente y su costo es controlable por región, lo que
  permite estudiar el balanceo de carga.

### D-002 — C++17 como lenguaje
- **Estado:** Reemplazada por D-008 (2026-11-30).

### D-003 — OpenMP como modelo de paralelismo (`schedule(static|dynamic|guided)`)
- **Estado:** Reemplazada por D-009 (2026-11-30).
- **Nota:** la intención experimental (comparar estático, dinámico y guided con chunks variables) se
  conserva en D-009.

### D-004 — CMake con modos Release y Debug
- **Estado:** Reemplazada por D-008 (Maven) y D-012 (perfil de ejecución de los benchmarks).

### D-005 — Separar la lógica de render de la estrategia de paralelización ("RayTracer no conoce OpenMP")
- **Estado:** Vigente, reformulada en D-011 para Java.

### D-006 — Medición con `std::chrono::steady_clock`
- **Estado:** Reemplazada por D-012 (`System.nanoTime()` + metodología para la JVM).

### D-007 — Documentación en tres niveles (CLAUDE.md operativo, DEVLOG cronológico, docs/ especializado)
- **Estado:** Vigente.

---

## Decisiones vigentes (stack Java)

### D-008 — Java 21 LTS + Maven + JUnit 5
- **Fecha:** 2026-11-30 · **Estado:** Vigente · **Reemplaza:** D-002, D-004.
- **Decisión:** el proyecto se desarrolla en Java 21 LTS, con build Maven, pruebas JUnit 5 y
  exportación PNG mediante `javax.imageio.ImageIO`.
- **Motivo:** decisión tecnológica del equipo. Java ofrece primitivas de concurrencia explícitas
  (`java.util.concurrent`) que permiten implementar y explicar cada estrategia de planificación
  sin directivas opacas.
- **Consecuencias:**
  - Desaparecen CMake, OpenMP, `include/` y el binomio Release/Debug.
  - El rendimiento absoluto no es comparable con una versión C++. El estudio es relativo
    (speedup entre estrategias en el mismo entorno).
  - El JIT y el GC exigen una metodología de medición específica (D-012).
  - Maven no estaba instalado en la máquina de desarrollo; resuelto por D-017.

### D-009 — Estrategias de planificación implementadas explícitamente
- **Fecha:** 2026-11-30 · **Estado:** Vigente · **Reemplaza:** D-003.
- **Decisión:**
  - Secuencial: un único hilo.
  - Estática: `ExecutorService` de tamaño fijo con reparto previo de tiles por worker.
  - Dinámica: contador compartido `AtomicInteger` con chunk configurable. La `BlockingQueue` queda
    como variante opcional para medir el costo de coordinación.
  - Work stealing: `ForkJoinPool` propio, como extensión experimental.
  - Guided: implementación manual opcional (no existe un equivalente directo en Java).
- **Motivo:** cada mecanismo es visible en el código y defendible. `AtomicInteger` es el mecanismo
  dinámico de menor overhead y más fácil de razonar. La cola permite contrastarlo.
- **Estado de validación:** revisado en la Fase 3: la variante con `BlockingQueue` no se
  implementa (ver D-027).

### D-010 — Prohibición de `parallelStream()` y del pool común
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:** no se usan `parallelStream()`, `Arrays.parallel*`, `ForkJoinPool.commonPool()` ni
  los ejecutores por defecto de `CompletableFuture` para renderizar.
- **Motivo:** ocultan la estrategia de reparto (que es el objeto de estudio), no permiten fijar con
  precisión el número de hilos y comparten el pool con el resto de la JVM.

### D-011 — Paquetes Java y aislamiento de la concurrencia
- **Fecha:** 2026-11-30 · **Estado:** Vigente · **Reformula:** D-005.
- **Decisión:** paquetes `app`, `core`, `io`, `renderer`, `scheduler`, `benchmark`.
  `RenderScheduler` pasa a su propio paquete `scheduler` (en v1.0 estaba en `renderer`). Se agrega
  `io` (escenas y PNG). `core` y `renderer` no importan `java.util.concurrent`.
- **Motivo:** la regla "el render no conoce la concurrencia" queda verificable por dependencias de
  paquete. Separar `io` mantiene `ImageIO` fuera del núcleo y del tiempo medido.

### D-012 — Metodología de medición para la JVM
- **Fecha:** 2026-11-30 · **Estado:** Vigente · **Reemplaza:** D-006, y D-004 en lo relativo a modos.
- **Decisión:** `System.nanoTime()`; iteraciones de calentamiento descartadas; ≥ 5 repeticiones
  medidas; una JVM nueva por configuración (lanzada desde `run_benchmarks.py`); heap fijo
  (`-Xms` = `-Xmx`); creación del pool, carga de escena y escritura PNG fuera del tiempo medido; el
  baseline del speedup es la estrategia secuencial; benchmarks sin `-ea`.
- **Motivo:** sin calentamiento, las primeras repeticiones miden el intérprete y la compilación
  JIT, no el algoritmo.

### D-013 — JMH solo para microbenchmarks opcionales
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:** el benchmark principal (render completo) usa el `BenchmarkRunner` propio. JMH,
  si se usa, se limita a componentes aislados (por ejemplo, la intersección rayo-esfera).
- **Motivo:** el runner propio necesita exportar métricas por worker y CSV a medida, y debe
  entenderse en la defensa. JMH agrega complejidad sin cubrir esas necesidades.

### D-014 — Consistencia bit a bit y determinismo
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:** todas las estrategias deben producir un buffer idéntico bit a bit al secuencial.
  El color de cada píxel depende solo de `(x, y)`, la escena y la configuración, nunca del hilo ni
  del orden. Muestreo con RNG sembrado por píxel. Para funciones trascendentales que afecten el
  resultado se prefiere `StrictMath`.
- **Motivo:** desde Java 17 la aritmética `double` es estricta (JEP 306), pero `Math.sin/pow/...`
  pueden usar intrínsecos del JIT con resultados distintos a los del intérprete. Comparar bit a bit
  detecta carreras reales sin ambigüedad.
- **Si no se logra:** documentar la causa y definir una tolerancia explícita en una nueva decisión.

### D-015 — Escenas experimentales: agregar `stress.scene`
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:** las escenas son `basic` (pruebas y demo), `balanced`, `unbalanced` y `stress`.
- **Motivo:** el plan v1.0 listaba solo basic, balanced y unbalanced, pero su matriz experimental
  usaba balanced, unbalanced y stress. Se corrige esa incoherencia.

### D-016 — Vector API como sustituto de SIMD (opcional, avanzado)
- **Fecha:** 2026-11-30 · **Estado:** Propuesta.
- **Decisión:** la extensión "SIMD" del plan v1.0 se reinterpreta como uso opcional de
  `jdk.incubator.vector`.
- **Consecuencias:** en Java 21 es un módulo en incubación (`--add-modules jdk.incubator.vector`).
  Solo se aborda si el MVP y los experimentos obligatorios están completos.

### D-017 — Maven instalado localmente (sin Maven Wrapper)
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:** instalar Apache Maven 3.9.16 (última 3.9.x estable; 4.0 aún en release candidate)
  desde repo.maven.apache.org, con verificación SHA-512, en `%USERPROFILE%\tools\apache-maven-3.9.16`.
  Se configuran `MAVEN_HOME` y el PATH de usuario. No requiere permisos de administrador.
- **Motivo:** decisión del equipo. winget no ofrece el paquete y Chocolatey requiere permisos de
  administrador.
- **Consecuencias:** quien clone el repositorio necesita Maven ≥ 3.9 instalado (documentar en el
  README). Agregar Maven Wrapper más adelante sigue siendo posible.

### D-018 — Paquete raíz y build mínimo
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:** paquete raíz `prte`, coordenadas Maven `prte:prte:0.1.0-SNAPSHOT`. JUnit 5 es la
  única dependencia (scope test). Versiones de plugins fijadas en `pom.xml`. Tests con `-ea` y
  `java.awt.headless=true`. Compilación con `-Xlint:all`.
- **Motivo:** el proyecto no se publica como librería, así que no necesita un dominio inverso.
  Fijar versiones de plugins hace el build reproducible desde un entorno limpio.

### D-019 — Modelo de sombreado y formato de escena
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:**
  - Sombreado Whitted simplificado: ambiente + Lambert + Blinn-Phong por luz puntual (sin
    atenuación) + sombras duras + reflexión `local·(1−r) + r·reflejado` hasta `maxDepth`.
  - Se agrega `Light` a `core` (no estaba en la lista original de clases).
  - Buffer `float` RGB lineal; la gamma 2.2 y el recorte solo al exportar.
  - Formato `.scene` posicional, con errores que indican archivo y línea. `background` y
    `ambient` son opcionales con valor negro; `camera` es obligatoria.
  - Un píxel = un rayo primario por su centro (sin antialiasing; no hay RNG por ahora).
  - Valores por defecto de la CLI: 640×480, profundidad 5, tile 16.
- **Motivo:** cubre el alcance obligatorio (difuso, sombras, reflexiones, materiales) con el
  mínimo de complejidad. La profundidad de reflexión es la palanca principal para crear
  diferencias de costo entre regiones en las escenas desbalanceadas.

### D-020 — `RenderScheduler` y `TileGrid` adelantados a la Fase 1
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:** la interfaz `RenderScheduler`, `RenderResult`, `TileGrid` y `SequentialScheduler`
  se implementan en la Fase 1, no en la 2.
- **Motivo:** el render secuencial pasa desde el inicio por la misma ruta (tiles + planificador)
  que usarán las estrategias paralelas. Así la referencia T_s no tiene un camino de código distinto
  al de los planificadores paralelos.

### D-021 — Fin de línea LF y salida de consola en ASCII
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:** `.gitattributes` con `* text=auto eol=lf`. Los mensajes de consola (stdout/stderr)
  se escriben sin tildes; los comentarios y la documentación sí las conservan.
- **Motivo:** la consola de Windows mostró los caracteres acentuados corruptos. LF evita
  diferencias de fin de línea en el repositorio.

### D-022 — `PoolScheduler`: base común con hilos pre-arrancados y `TileIterator`
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:**
  - Estática, dinámica y guided heredan de una base abstracta que crea un `ThreadPoolExecutor`
    de *p* hilos con `prestartAllCoreThreads()`.
  - En cada render se lanzan *p* workers con el mismo bucle de render. Cada estrategia solo
    aporta un `TileIterator` por worker (cómo obtiene el siguiente tile).
  - La planificación (`plan`) se ejecuta dentro del tiempo medido.
- **Motivo:**
  - `Executors.newFixedThreadPool` crea los hilos de forma perezosa, así que el primer render
    habría medido la creación de hilos.
  - Compartir el bucle evita duplicar lógica (regla de CLAUDE.md) y garantiza que las
    estrategias solo difieren en el reparto, que es justo la variable estudiada.

### D-023 — Métricas por worker dentro de `RenderStats` y `RenderResult`; `TileMap`
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:**
  - En lugar de una clase `WorkerStats` en `benchmark`, `RenderStats` incorpora `busyNanos`
    (lo registra el planificador) y `RenderResult` incorpora `tileOwner[]` e `imbalance()`.
  - `renderer.TileMap` genera la imagen de distribución de tiles (en `renderer` para que
    `io` solo dependa de `core`).
- **Motivo:** ya existía un objeto por worker (`RenderStats`), así que una segunda clase paralela
  habría sido redundante. Los datos se generan sin costo de sincronización adicional.

### D-024 — ForkJoin puede usar más hilos distintos que *p* (hallazgo)
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Hallazgo:** en `ParallelConsistencyTest` (forkjoin, grain 8, *p* = 4) participaron más de 4
  hilos distintos. Cuando un worker se bloquea en `join` esperando una subtarea robada, el
  `ForkJoinPool` puede activar un hilo de compensación para mantener el paralelismo.
- **Decisión:** se acepta como comportamiento de la estrategia.
  - Los tests de forkjoin solo exigen ≥ 1 worker registrado.
  - `imbalance()` usa `max(p, workers registrados)` como denominador.
  - La imagen y los conteos de trabajo siguen siendo idénticos.

### D-025 — Diseño de las escenas experimentales
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:**
  - `balanced`: rejilla uniforme de 12×7 esferas iguales delante de un muro.
  - `unbalanced`: cielo vacío en los 2/3 superiores y un cúmulo de 102 esferas espejo/oro con 4
    luces en la franja inferior.
  - `stress`: 240 esferas aleatorias reflectantes, 3 luces y un muro.
  - Se generaron una sola vez con un script determinista (semillas fijas). Solo se versionan los
    `.scene`.
- **Motivo:**
  - Como los tiles van en orden por filas, concentrar el costo en una **franja horizontal**
    perjudica justo al reparto estático por bloques.
  - Las luces extra encarecen solo los píxeles con geometría: un píxel de cielo hace 1
    intersección rayo/102 esferas, un píxel del cúmulo hace hasta 6 rebotes con 4 rayos de
    sombra cada uno.
  - Verificado con `render --strategy static --threads 8`: los 3 workers de la franja inferior
    hicieron el 77 % de los rayos.

### D-026 — Diseño del benchmark
- **Fecha:** 2026-11-30 · **Estado:** Vigente. Concreta D-012.
- **Decisión:**
  - **Comando `bench`:** una configuración por JVM, K = 3 de calentamiento y N = 5 medidas. Se
    reutiliza el pool y el buffer.
  - **Estadísticos:** mediana como valor principal; también media, desviación muestral, mín. y
    máx.
  - **`--verify`:** compara bit a bit con el secuencial, fuera de la medición.
  - **CSV:** una fila por configuración, con tiempos individuales, tiempo ocupado por worker
    (repetición mediana) y entorno.
  - **Speedup, eficiencia y overhead:** se calculan en Python, porque el secuencial se mide en
    otra JVM.
  - **JVM:** `-Xms1g -Xmx1g -XX:+UseG1GC`.
- **Motivo:** la prueba preliminar en frío (JVM nueva, sin calentamiento) daba tiempos
  dominados por la compilación JIT: 8 hilos resultaron más lentos que 4. Con calentamiento, la
  desviación bajó a CV ≤ 5 %.

### D-027 — Variante dinámica con `BlockingQueue` no implementada
- **Fecha:** 2026-11-30 · **Estado:** Vigente. Revisa la nota de D-009.
- **Decisión:** la estrategia dinámica usa solo `AtomicInteger`. La variante con cola, que D-009
  dejaba como opcional, no se implementa.
- **Motivo:** el contador atómico ya es el mecanismo explícito de reparto bajo demanda. La
  comparación de costo de coordinación se aborda variando el chunk (1 → 32) y con guided, que
  usa CAS. Una cola agregaría una estrategia más sin cambiar la pregunta de investigación.

### D-028 — Medir rendimiento de ráfaga; pausa entre repeticiones y exclusión de series inestables
- **Fecha:** 2026-11-30 · **Estado:** Vigente. Complementa D-026.
- **Hallazgo:** con carga sostenida en todos los núcleos durante ≳ 2,6 s, el portátil se vuelve
  ~7 veces más lento y no se recupera. La carga sostenida en un solo núcleo no se degrada. Se
  descartaron GC, safepoints, heap y deoptimización del JIT (EXPERIMENTS §6).
- **Decisión:**
  - `bench --cooldown-ms M` agrega una pausa antes de cada repetición, fuera de la medición.
  - `run_benchmarks.py`:
    - excluye las series con max/min > 1,5;
    - si una configuración se repitió con pausa, la serie con pausa **reemplaza** a la anterior;
    - las series excluidas o reemplazadas se informan en `summary.md`.
  - Las 3 configuraciones de 1080p se repitieron con 5 s de pausa.
  - `CsvExporter` rechaza agregar filas a un CSV con otro encabezado: la columna nueva había
    desalineado un archivo existente, que se migró y cuya versión original se conserva.
- **Motivo:** no se puede eliminar el comportamiento de la plataforma. Lo correcto es medir de
  forma reproducible un régimen definido (ráfaga), documentarlo y no mezclar series de regímenes
  distintos.
- **Consecuencia:** los resultados representan rendimiento de ráfaga. Es una limitación
  declarada.

### D-029 — Resultados experimentales versionados en `docs/results/`
- **Fecha:** 2026-11-30 · **Estado:** Vigente.
- **Decisión:** la ejecución final (`raw.csv`, `summary.*`, metadatos, gráficos y serie de carga
  sostenida) se copia a `docs/results/`. `output/` sigue ignorado por Git.
- **Motivo:** `EXPERIMENTS.md` y la defensa citan cifras concretas. La evidencia debe viajar con
  el repositorio para ser verificable (~0,5 MB).
