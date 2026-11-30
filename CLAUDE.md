# CLAUDE.md — PRTE (Parallel Ray Tracing Engine)

Memoria operativa del proyecto: reglas, arquitectura vigente y estado actual.
No es una bitácora (ver `docs/DEVLOG.md`). Mantener compacto.

- Última actualización: 2026-11-30
- Estado: Fase 1 completada → siguiente: Fase 2 (planificación estática)

---

## 1. Identidad

**Tipo:** proyecto universitario de Computación Paralela y Distribuida.

**Objetivo:** motor de Ray Tracing propio que permita comparar experimentalmente la ejecución
secuencial frente a distintas estrategias de planificación paralela.

**Pregunta de investigación:** ¿En qué medida las estrategias de planificación estática y dinámica
mejoran el rendimiento de un motor de Ray Tracing, considerando distintas cargas de trabajo y
cantidades de hilos?

**Objetivos específicos:**
1. Ray Tracer secuencial funcional.
2. Versiones paralelas con planificadores explícitos en Java.
3. Comparar estática, dinámica y, como extensión, work stealing (y guided opcional).
4. Evaluar el impacto del número de hilos y del tamaño de chunk.
5. Analizar speedup, eficiencia, throughput, overhead y balance de carga.
6. Resultados reproducibles y técnicamente justificables.

## 2. Stack tecnológico (vigente)

| Área | Tecnología |
|---|---|
| Lenguaje | Java 21 LTS |
| Build | Maven (`pom.xml`) |
| Concurrencia | `ExecutorService`, `AtomicInteger` / `BlockingQueue`, `ForkJoinPool` |
| Pruebas | JUnit 5 |
| Imagen | `javax.imageio.ImageIO` (PNG), modo headless |
| Medición | `System.nanoTime()` + runner de benchmark propio |
| Microbenchmarks | JMH (opcional, solo componentes aislados) |
| Análisis | CSV + Python (`scripts/`) |

C++, CMake y OpenMP **no** son tecnologías del proyecto (reemplazadas, ver D-002 a D-004).
No agregar dependencias sin justificarlas en `docs/DECISIONS.md`.

## 3. Reglas arquitectónicas

Paquetes en `src/main/java/prte/`: `app`, `core`, `io`, `renderer`, `scheduler`, `benchmark`.
El detalle está en `docs/ARCHITECTURE.md`.

**Regla fundamental:** `core` y `renderer` **no** importan `java.util.concurrent`, no crean
`Thread` y no conocen la estrategia de ejecución. `RayTracer` renderiza un `Tile`, y el
`RenderScheduler` decide quién renderiza cada tile y cuándo.

**Prohibido:**
- `parallelStream()`, `Arrays.parallelSetAll` o similares como sustituto de un planificador.
- `ForkJoinPool.commonPool()` y los ejecutores por defecto de `CompletableFuture` en el render
  (cada estrategia usa su propio pool con paralelismo explícito).
- `Random` compartido o `ThreadLocalRandom` en el render. Si se muestrea, usar un RNG determinista
  sembrado por coordenada de píxel.
- Escrituras de dos tareas sobre el mismo píxel (los tiles son disjuntos).
- Estado mutable compartido sin sincronización. Contadores por hilo en objetos propios de cada
  worker, agregados al final (evitar false sharing).
- Duplicar lógica de render entre estrategias.
- Incluir creación del pool, carga de escena o escritura PNG dentro del tiempo medido.

**Consistencia:** todas las estrategias deben producir un buffer **idéntico bit a bit** al
secuencial, para la misma escena y configuración.

## 4. Alcance funcional

**Obligatorio:** cámara, rayos primarios, esferas, intersecciones, materiales, iluminación difusa,
sombras, reflexiones, PNG; estrategias secuencial, estática y dinámica; número de hilos y chunk
configurables; benchmark con CSV; escenas balanced, unbalanced y stress; medición del trabajo por
hilo.

**Extensiones (no deben comprometer lo obligatorio):** work stealing con `ForkJoinPool`, guided
manual, mapa de distribución de tiles por hilo, JMH, Vector API (incubadora).

## 5. Reglas de trabajo con IA

**Antes de modificar:** leer este documento → revisar el estado de Git → inspeccionar los archivos
relacionados → identificar impactos → proponer antes de cambios arquitectónicos. No asumir que algo
no existe sin buscarlo.

**Durante:** respetar las decisiones vigentes; no salir del alcance pedido; preferir soluciones
simples y medibles; no ocultar errores con valores por defecto arbitrarios; no inventar resultados;
no afirmar que algo funciona sin comprobarlo; no borrar tests para que el build pase.

**Después de cada tarea:**
1. `mvn verify` (compilar y probar).
2. Revisar regresiones.
3. Actualizar `docs/DEVLOG.md`.
4. Actualizar este archivo si cambió el estado operativo.
5. Registrar decisiones en `docs/DECISIONS.md`.
6. Informar los archivos modificados y la validación.

Si algo no pudo probarse, decirlo explícitamente.

## 6. Documentación

| Archivo | Contenido |
|---|---|
| `docs/PROJECT_PLAN.md` | Alcance, fases y criterios de aceptación |
| `docs/ARCHITECTURE.md` | Paquetes, clases, flujo y modelo de concurrencia |
| `docs/DECISIONS.md` | Registro de decisiones (las reemplazadas se marcan, no se borran) |
| `docs/DEVLOG.md` | Bitácora cronológica |
| `docs/EXPERIMENTS.md` | Metodología de benchmark y resultados reales |
| `docs/PRESENTATION.md` | Demo y defensa (se crea en la Fase 6) |

Cuando cambie una decisión: registrarla en DECISIONS (marcando la anterior como reemplazada) →
ARCHITECTURE si aplica → este archivo.

## 7. Estado actual

**Fase:** 1 completada (2026-11-30). Siguiente: Fase 2.

- [x] Problema, dominio y estrategias definidas.
- [x] Arquitectura preliminar (Java).
- [x] Documentación base adaptada a Java.
- [x] Repositorio Git (rama `main`), `pom.xml`, `.gitignore`, README.
- [x] Motor secuencial (difuso, Blinn-Phong, sombras, reflexiones, PNG, `.scene`).
- [ ] Paralelización (estática, dinámica).
- [ ] Benchmark.
- [ ] Validación y presentación.

**Entorno verificado (2026-11-30):** JDK 21.0.13 (Microsoft); Maven 3.9.16 instalado en
`%USERPROFILE%\tools\apache-maven-3.9.16` (PATH de usuario, D-017); Git 2.52; Python 3.12.
CPU i7-13620H híbrida (6 P + 4 E, 16 hilos lógicos).

**Próximo objetivo:** Fase 2. `StaticScheduler` (pool fijo, reparto previo de tiles),
opción `--strategy`/`--threads` en `render`, `ParallelConsistencyTest` y `SchedulerCoverageTest`.

**Último estado validado (2026-11-30):** `mvn clean verify` → BUILD SUCCESS, 36/36 tests, sin
advertencias. `java -jar target/prte-0.1.0-SNAPSHOT.jar render --scene scenes/basic.scene`
genera `output/images/basic.png`, revisada visualmente (sombras y reflejos correctos).

## 8. Criterios de calidad

Estrategias funcionales · imágenes idénticas al secuencial · mediciones reproducibles · diferencias
de rendimiento explicadas con datos · sin condiciones de carrera · compila desde un entorno limpio ·
demo en menos de 5 minutos.

## 9. Restricciones

No priorizar la UI sobre la medición. No sobrediseñar. No presentar resultados simulados como
experimentales. No asumir que más hilos es más rápido, ni que dynamic supera a static sin evidencia.
No agregar extensiones antes de validar el MVP.

## 10. Cierre de sesión

Resumir cambios → pruebas y resultados → pendientes → actualizar DEVLOG → actualizar CLAUDE.md
solo si cambió el estado → siguiente paso recomendado. Otra sesión debe poder continuar leyendo
solo la documentación.
