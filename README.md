# PRTE — Parallel Ray Tracing Engine

Motor de Ray Tracing propio, escrito en Java, para comparar experimentalmente la ejecución
secuencial con distintas estrategias de planificación paralela (estática, dinámica y work stealing).
Proyecto universitario de Computación Paralela y Distribuida.

> Estado: Fase 0 (entorno). El motor de render aún no está implementado.

## Requisitos

- JDK 21 (probado con OpenJDK 21.0.13, Microsoft)
- Apache Maven ≥ 3.9 (probado con 3.9.16)
- Python 3 (solo para scripts de análisis, a partir de la Fase 4)

## Compilar y probar

```sh
mvn clean verify
```

## Ejecutar

Por ahora solo existe la verificación de entorno:

```sh
java -jar target/prte-0.1.0-SNAPSHOT.jar             # pool = availableProcessors
java -jar target/prte-0.1.0-SNAPSHOT.jar --threads 4
```

## Documentación

- `CLAUDE.md`: memoria operativa y reglas del proyecto
- `docs/PROJECT_PLAN.md`: alcance y fases
- `docs/ARCHITECTURE.md`: arquitectura
- `docs/DECISIONS.md`: registro de decisiones
- `docs/EXPERIMENTS.md`: metodología experimental
- `docs/DEVLOG.md`: bitácora
