# DEVLOG — PRTE

Bitácora cronológica. Las entradas más recientes van primero.

---

## 2026-12-02 — Ajustes de la defensa tras la revisión de un compañero

**Contexto:** la revisión señaló que la demo en vivo no comparaba secuencial con paralelo, no
mostraba que el programa se ajusta al equipo, que la diapositiva 2 decía "6 rebotes" (son 5) y
que el código lo explicaba un solo integrante. La portada ya estaba completa en el mazo publicado
(la revisión se hizo sobre una exportación .pptx anterior).

**Realizado:**
- `docs/PRESENTATION.md` y `docs/GUION_PRESENTACION.pdf`: la demo empieza con `prte env` y agrega
  `bench --strategy sequential` para calcular el speedup; instrucciones para el equipo del
  profesor (Java 21, `.jar` precompilado + `scenes/`, `--threads` según `env`); el recorrido del
  código se reparte entre Carlos y Débora; tiempos del guion reajustados.
- Diapositivas: "5 rebotes" en la 2; la 7 pasa a "Cuatro pasos" (env + secuencial).
- `AGENTS.md` (copia de este documento para otros agentes) y el PDF del guion pasan a Git.

**Ensayo de los pasos nuevos (unbalanced, 1280×720, 8 hilos):**
- `env` → 16 procesadores; prueba de pool con 16 hilos distintos.
- sequential: mediana 497 y 502 ms (dos corridas); static: 161 ms, desbalance 2,16; dynamic:
  86 ms, desbalance 1,00 → speedup ≈ 3,1× y ≈ 5,8×. Los 3 workers inferiores en static: 77 % de
  los rayos. Coherente con la matriz (488 ms secuencial).
- **Hallazgo:** `--strategy sequential --threads 8` es rechazado por la CLI ("--threads no aplica a
  la estrategia sequential"); el guion lo advierte.

**Guion completo (`docs/GUION_COMPLETO.pdf`, 29 págs.):** una página por diapositiva (render de la
versión publicada del mazo + qué decir + recuadro conceptual), recorrido del código con los
fragmentos reales numerados y explicados línea a línea, anexo de código para preguntas
(secuencial, guided, desbalance, benchmark, hilos por defecto) y respuestas rápidas. En el guion
corto se corrigió la referencia del test: la comparación principal está en
`ParallelConsistencyTest.java:122`, no en la 105.

---

## 2026-11-30 — Fases 2 a 7 completadas

Commits: `8cd163b` (Fases 2–4), `b57afbe` (Fase 5), `21e4826` (Fase 6) y el cierre de la Fase 7.

**Fases 2–4 (planificadores, escenas, benchmark):**
- `PoolScheduler` (D-022): pool con hilos pre-arrancados y un bucle de render común. Cada
  estrategia aporta solo su `TileIterator`.
  - `StaticScheduler`: bloques y cíclico.
  - `DynamicScheduler`: `AtomicInteger`.
  - `GuidedScheduler`: CAS.
  - `ForkJoinScheduler`: work stealing.
- `RenderResult` registra el tiempo ocupado por worker, `tileOwner` y el desbalance (D-023).
  `TileMap` y `render --tilemap` lo visualizan.
- Escenas `balanced`, `unbalanced` y `stress` (D-025), generadas con un script de un solo uso con
  semillas fijas.
- `benchmark`: `BenchmarkRunner`, `Statistics` y `CsvExporter`. Comando `bench` con `--verify`.
  `scripts/run_benchmarks.py` lanza una JVM por configuración y genera análisis y gráficos.
- **Incidencia:** un test de forkjoin falló porque participaron más de *p* hilos distintos. Es el
  comportamiento de los hilos de compensación de `ForkJoinPool` (D-024): la imagen era correcta,
  así que se ajustaron el test y el cálculo del desbalance.
- **Observación:** la prueba preliminar sin calentamiento dio 8 hilos más lentos que 4. Con
  calentamiento, la desviación bajó a CV ≤ 5 % (D-026).

**Fase 5 (experimentos):**
- Matriz E1 + E2 + E3: 118 configuraciones con `--verify`. Todas las imágenes fueron idénticas
  bit a bit.
- **Incidencia:** las configuraciones paralelas de 1080p dieron speedup ≈ 1.
  - Se investigó: GC, safepoints, heap y JIT quedaron descartados con logs de la JVM.
  - Se confirmó que, tras ~2,6 s de carga en todos los núcleos, el portátil se vuelve ~7 veces
    más lento (E4).
  - Se agregó `--cooldown-ms`, se repitieron las 3 series afectadas y se implementó la exclusión
    de series inestables o reemplazadas (D-028).
- **Incidencia:** un error propio. La nueva columna `cooldown_ms` se agregó a un CSV existente
  con encabezado anterior y desalineó las filas nuevas. El CSV se migró, conservando el original
  (`raw.before-migration.csv`), y ahora `CsvExporter` rechaza encabezados distintos (con su test).
- Resultados versionados en `docs/results/` (D-029). Análisis en `EXPERIMENTS.md` §7.

**Fase 6 (demo):** guion ensayado tal como está escrito; los comandos tardan ~6 s. Mapas de
tiles revisados visualmente (static: franjas; dynamic: intercalado).

**Fase 7 (validación):**
- `mvn clean verify` en un **clon limpio** del repositorio → 127/127; render, `bench --verify` y
  `run_benchmarks.py --quick` funcionan desde el clon.
- `ParallelConsistencyTest` + `SchedulerCoverageTest`: 5 corridas adicionales sin fallos (más de
  10 corridas de la suite completa en total durante la sesión).
- Regla de arquitectura comprobada: ni `core` ni `renderer` tienen imports de
  `java.util.concurrent`, `new Thread` ni `synchronized`, y no hay `parallelStream`/`commonPool()`
  en el código.
- Documentación revisada para que sea coherente (ver la verificación al final de la sesión).

**No realizado (opcional):** JMH, Vector API, variante con `BlockingQueue` (D-027), barrido del
tamaño de tile, fijación de hilos a núcleos y medición de la frecuencia.

**Siguiente paso recomendado:** ensayar la defensa con `PRESENTATION.md`. Si se quiere
profundizar: aislar el efecto de los núcleos P/E fijando hilos a núcleos, y medir el rendimiento
sostenido de forma explícita.

---

## 2026-11-30 — Fase 1 completada: motor secuencial

**Realizado:**
- Commit inicial `9363136` (Fase 0).
- `core`: Vec3, Ray, Camera, Material, Sphere, Light, HitRecord, Scene, ImageBuffer.
- `renderer`: RayTracer (ambiente + Lambert + Blinn-Phong + sombras + reflexión recursiva), Tile,
  TileGrid, RenderStats (contadores por worker).
- `scheduler`: interfaz RenderScheduler, RenderResult, SequentialScheduler (adelantados, D-020).
- `io`: SceneLoader (formato `.scene` con errores por línea) y PngWriter (gamma 2.2).
- `app`: CliOptions con los subcomandos `env`, `render` y `help`. Main mide el render por separado
  de la carga de escena y de la escritura PNG.
- `scenes/basic.scene`: suelo, 3 esferas (difusa, espejo, brillante) y 2 luces.
- `.gitattributes` (LF) y salida de consola en ASCII (D-021).
- Decisiones D-019 a D-021.

**Validación ejecutada:**
- `mvn clean verify` → BUILD SUCCESS, 36 tests (CliOptions 4, EnvironmentCheck 4,
  Intersection 11, Vec3 4, PngWriter 2, SceneLoader 4, Rendering 7), 0 fallos, sin advertencias.
- Render de `basic.scene` a 800×600 con profundidad 5 y con profundidad 0. Ambas imágenes
  revisadas visualmente: sombras de dos luces, reflejos en el espejo y el suelo; sin reflejos con
  `--depth 0`.
- Errores de la CLI: archivo inexistente → mensaje claro, salida 1; sin argumentos → uso, salida 2.
- Regla de arquitectura: ni `core` ni `renderer` contienen `java.util.concurrent`, `Thread`,
  `synchronized` ni `parallelStream` (solo menciones en comentarios).

**Observaciones (ejecución única, sin calentamiento, NO son datos experimentales):**
- 800×600 con profundidad 5: render ≈ 100 ms; 1.63 M rayos (480 k primarios, 763 k de sombra,
  386 k de reflexión). La escritura PNG (≈ 180 ms) supera al render, lo que confirma la necesidad
  de excluirla de la medición.
- La escena básica es liviana. Las escenas `balanced`, `unbalanced` y `stress` deberán tener
  bastante más carga (más esferas y profundidad) para que los tiempos sean medibles con poco ruido.

**Pendiente / limitaciones conocidas:**
- `Scene.closestHit` es lineal en el número de esferas (sin estructura de aceleración). Es
  aceptable y además útil para controlar la carga.
- `Vec3` inmutable genera muchas asignaciones. No se optimiza sin medir antes (posible tema de la
  Fase 5).

**Siguiente paso:** Fase 2: `StaticScheduler`, `--strategy` / `--threads` en `render` y tests de
consistencia paralela.

---

## 2026-11-30 — Fase 0 completada

**Realizado:**
- `git init -b main` (sin commits todavía).
- `pom.xml`: Java 21, JUnit 5.11.4, compiler 3.13.0, Surefire 3.5.2, jar 3.4.2 con Main-Class (D-018).
- `.gitignore` (`target/`, `output/`, IDE, Python) y `README.md`.
- `prte.app.Main` (`--threads N`, con validación) y `prte.app.EnvironmentCheck`: informa JDK, SO,
  `availableProcessors()`, memoria, y ejecuta 4·N tareas en un pool fijo de N hilos.
- `EnvironmentCheckTest` (5 tests): tareas completadas, hilos ≤ tamaño del pool, pool de 1 hilo,
  argumentos inválidos y parseo de la CLI.

**Validación ejecutada:**
- `mvn clean verify` → BUILD SUCCESS. 5 tests, 0 fallos. Sin advertencias de `-Xlint:all`.
- `java -jar target/prte-0.1.0-SNAPSHOT.jar` → 16 procesadores; 64/64 tareas en 16 hilos distintos.
- `--threads 4` → 16/16 tareas en 4 hilos distintos.
- `--threads 0` → mensaje de error y código de salida 2.

**Criterio de aceptación de la Fase 0:** cumplido.

**Pendiente:** primer commit (realizado después, `9363136`). Los paquetes `core`,
`io`, `renderer`, `scheduler` y `benchmark` y las carpetas `scenes/` y `scripts/` se crean en su
fase correspondiente (no se dejan carpetas vacías).

**Siguiente paso:** Fase 1, empezando por `Vec3`, `Ray`, `Sphere` + `IntersectionTest`.

---

## 2026-11-30 — Instalación de Maven

**Realizado:**
- Descargado Apache Maven 3.9.16 (`apache-maven-3.9.16-bin.zip`) desde repo.maven.apache.org.
- SHA-512 verificado contra el `.sha512` oficial: coincide.
- Extraído en `C:\Users\amaik\tools\apache-maven-3.9.16`.
- Variables de usuario: `MAVEN_HOME` y `PATH` (+ `...\bin`). Decisión registrada en D-017.

**Verificación:** `mvn -v` → Apache Maven 3.9.16, Java 21.0.13.1 (Microsoft), encoding UTF-8.

**Nota:** las terminales abiertas antes de la instalación deben reiniciarse para ver el nuevo PATH.

**Siguiente paso:** resto de la Fase 0 (`git init`, `.gitignore`, `pom.xml`, estructura de
paquetes, programa de prueba).

---

## 2026-11-30 — Redefinición del stack a Java y documentación base

**Contexto:** el plan inicial v1.0 proponía C++17 / OpenMP / CMake. El equipo decidió desarrollar en
Java 21. El directorio del proyecto estaba vacío: no existía documentación previa, código ni
repositorio Git.

**Realizado:**
- Creados `CLAUDE.md`, `docs/PROJECT_PLAN.md`, `docs/ARCHITECTURE.md`, `docs/DECISIONS.md`,
  `docs/EXPERIMENTS.md` y `docs/DEVLOG.md`, adaptados a Java 21 / Maven / JUnit 5.
- Decisiones del plan v1.0 registradas retroactivamente (D-001 a D-007). Las de C++, OpenMP, CMake y
  `steady_clock` quedan marcadas como reemplazadas.
- Nuevas decisiones D-008 a D-016 (stack, estrategias, prohibición de `parallelStream`, paquetes,
  metodología JVM, JMH, determinismo, escena stress, Vector API).
- Corregida una incoherencia del plan v1.0: escenas frente a matriz experimental (falta de
  `stress.scene`).

**Verificación del entorno (comandos ejecutados):**
- `java -version` → OpenJDK 21.0.13 LTS (Microsoft).
- `mvn -v` → **no encontrado**.
- `git --version` → 2.52.0. El repositorio aún no está inicializado.
- `python --version` → 3.12.7.
- CPU: i7-13620H, 10 núcleos (6 P + 4 E), 16 lógicos.

**No realizado (fuera del alcance de esta sesión):** código, `pom.xml`, `git init`, README,
estructura de carpetas de código. `docs/PRESENTATION.md` se crea en la Fase 6.

**Pendiente:**
- ~~Decidir entre instalar Maven o usar Maven Wrapper~~ → instalado (ver la entrada siguiente).
- Confirmar el paquete raíz (`prte` es provisional).

**Siguiente paso recomendado:** Fase 0. Resolver Maven, `git init`, `.gitignore`, `pom.xml`,
estructura de paquetes y un programa de prueba con `availableProcessors()` + `ExecutorService`.
