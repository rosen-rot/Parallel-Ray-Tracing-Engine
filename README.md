# PRTE — Parallel Ray Tracing Engine

Motor de Ray Tracing propio, escrito en Java, para comparar experimentalmente la ejecución
secuencial con distintas estrategias de planificación paralela (estática, dinámica y work stealing).
Proyecto universitario de Computación Paralela y Distribuida.

> Estado: Fase 1. Motor secuencial funcional; las estrategias paralelas están en desarrollo.

## Requisitos

- JDK 21 (probado con OpenJDK 21.0.13, Microsoft)
- Apache Maven ≥ 3.9 (probado con 3.9.16)
- Python 3 (solo para scripts de análisis, a partir de la Fase 4)

## Compilar y probar

```sh
mvn clean verify
```

## Ejecutar

```sh
# Renderizar una escena (secuencial) → output/images/basic.png
java -jar target/prte-0.1.0-SNAPSHOT.jar render --scene scenes/basic.scene
java -jar target/prte-0.1.0-SNAPSHOT.jar render --scene scenes/basic.scene --width 1280 --height 720 --depth 3

# Verificación de entorno (procesadores y prueba de pool)
java -jar target/prte-0.1.0-SNAPSHOT.jar env --threads 4

# Ayuda
java -jar target/prte-0.1.0-SNAPSHOT.jar help
```

El formato de las escenas (`scenes/*.scene`) está documentado en `prte.io.SceneLoader`.

## Documentación

- `CLAUDE.md`: memoria operativa y reglas del proyecto
- `docs/PROJECT_PLAN.md`: alcance y fases
- `docs/ARCHITECTURE.md`: arquitectura
- `docs/DECISIONS.md`: registro de decisiones
- `docs/EXPERIMENTS.md`: metodología experimental
- `docs/DEVLOG.md`: bitácora
