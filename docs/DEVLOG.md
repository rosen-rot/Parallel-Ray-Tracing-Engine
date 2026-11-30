# DEVLOG — PRTE

Bitácora cronológica. Las entradas más recientes van primero.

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
