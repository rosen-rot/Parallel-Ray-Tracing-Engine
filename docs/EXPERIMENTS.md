# EXPERIMENTS — PRTE

Metodología de benchmarking y validación (Java). Aún **no hay resultados**. Esta sección solo
debe contener datos medidos realmente, con su CSV de origen.

## 1. Métricas

| Métrica | Definición |
|---|---|
| Speedup | S(p) = T_s / T_p, donde T_s es la **estrategia secuencial** (no la paralela con 1 hilo) |
| Eficiencia | E(p) = S(p) / p |
| Throughput | píxeles / segundo (y rayos / segundo, si se cuentan) |
| Overhead relativo | (p · T_p − T_s) / T_s |
| Overhead del framework | T_estrategia(p = 1) / T_s − 1 |
| Desbalance | max(t_ocupado_worker) / media(t_ocupado_worker); 1.0 = balance perfecto |

T_p es la **mediana** de las repeticiones medidas. También se reportan la media y la desviación
estándar.

## 2. Protocolo de medición

1. Una JVM nueva por configuración (escena × estrategia × hilos × chunk × resolución), lanzada por
   `scripts/run_benchmarks.py`.
2. Flags de JVM fijos y registrados (por ejemplo, `-Xms` = `-Xmx`, mismo GC). Sin `-ea`.
3. Carga de escena y creación del pool **antes** de medir. El pool se reutiliza entre repeticiones.
4. Calentamiento: K renders descartados (valor inicial propuesto: 3; ajustar observando cuándo se
   estabiliza el tiempo).
5. N ≥ 5 renders medidos con `System.nanoTime()` alrededor de `scheduler.render(...)` únicamente.
6. Escritura PNG y CSV después de medir.
7. Misma calidad de imagen en todas las estrategias comparadas (misma escena, resolución,
   profundidad de reflexión y muestreo).

## 3. Entorno a registrar en cada CSV

Versión de JDK y proveedor, flags de JVM, CPU, núcleos físicos y lógicos
(`Runtime.availableProcessors()`), SO, plan de energía, si el equipo estaba conectado a la
corriente, fecha y commit de Git.

**Máquina de desarrollo (verificada el 2026-11-30):** Intel i7-13620H, 10 núcleos (6 P + 4 E),
16 hilos lógicos, Windows 11, OpenJDK 21.0.13 (Microsoft).

> Consideración: es una CPU **híbrida**. El reparto estático asigna el mismo trabajo a hilos que
> pueden acabar en núcleos E, más lentos. Esto puede generar desbalance incluso en escenas
> uniformes. Se debe analizar con `WorkerStats`, no asumir. Por encima de 10 hilos entran en juego
> el hyperthreading y los núcleos E, así que no se espera escalado lineal.

## 4. Matriz

| Dimensión | Valores |
|---|---|
| Escenas | balanced, unbalanced, stress |
| Estrategias | secuencial, estática, dinámica, work stealing, (guided) |
| Hilos | 1, 2, 4, 8, 10, 16 |
| Chunk | 1, 4, 8, 16, 32 tiles |
| Resolución | 640×480, 1280×720, 1920×1080 |
| Repeticiones | ≥ 5 medidas (+ calentamiento) |

La matriz completa es grande. Se puede ejecutar por bloques (por ejemplo, el barrido de chunk solo a
1280×720) y documentar qué subconjunto se ejecutó realmente.

## 5. Diseño de escenas

- **balanced:** objetos y materiales distribuidos uniformemente. Costo por tile similar.
- **unbalanced:** costo concentrado en una región (muchas esferas reflectantes con alta
  profundidad de rebote en un sector, fondo vacío en el resto). Es la escena donde el reparto
  estático por bloques contiguos debería sufrir. Es una hipótesis a verificar.
- **stress:** alta carga total (más objetos, más profundidad) para estudiar la escalabilidad.

## 6. Validación de corrección

- Buffer de cada estrategia × hilos × chunk idéntico bit a bit al secuencial (D-014).
- Cada tile renderizado exactamente una vez.
- Tests de consistencia repetidos varias veces por ejecución (las carreras son intermitentes).
- Suma de píxeles en `WorkerStats` = ancho × alto.

## 7. Resultados

Pendiente. Ninguna medición realizada todavía.
