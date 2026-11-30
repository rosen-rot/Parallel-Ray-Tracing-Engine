# EXPERIMENTS — PRTE

Metodología de benchmarking, resultados medidos y análisis. Todas las cifras provienen de
`docs/results/` (copia versionada de `output/benchmarks/run-final/`). Nada aquí es simulado.

## 1. Métricas

| Métrica | Definición |
|---|---|
| Speedup | S(p) = T_s / T_p, con T_s = estrategia **secuencial** (no la paralela con 1 hilo) |
| Eficiencia | E(p) = S(p) / p |
| Throughput | píxeles / segundo (Mpx/s), con la mediana |
| Overhead relativo | (p · T_p − T_s) / T_s (en `summary.csv`) |
| Overhead del framework | T_estrategia(p = 1) / T_s − 1 |
| Desbalance | max(t_ocupado_worker) / media(t_ocupado_worker); 1.0 = balance perfecto |

T_p es la **mediana** de las repeticiones medidas; se reportan también media, desviación
estándar muestral, mínimo y máximo (`raw.csv`).

## 2. Protocolo de medición

1. Una JVM nueva por configuración (`scripts/run_benchmarks.py`), con `-Xms1g -Xmx1g
   -XX:+UseG1GC` y sin `-ea`.
2. Carga de escena y creación del pool **antes** de medir. El pool se reutiliza entre
   repeticiones y sus hilos ya están creados (`prestartAllCoreThreads`).
3. 3 renders de calentamiento descartados y 5 medidos con `System.nanoTime()` alrededor de
   `scheduler.render(...)` únicamente. El buffer se reutiliza.
4. `--verify` en todas las configuraciones paralelas: la imagen final se compara **bit a bit** con
   un render secuencial, fuera de la medición. Resultado: **todas idénticas**.
5. Misma calidad en todas las estrategias: misma escena, resolución, profundidad 5 y tile 16×16.
6. Series con max/min > 1,5, o repetidas con pausa (§6), se excluyen y se informan en
   `summary.md`.

**Entorno (registrado en `metadata.json` y en cada fila del CSV):**
- **CPU:** Intel i7-13620H, 10 núcleos (6 P con HT + 4 E), 16 hilos lógicos, híbrida.
- **Sistema:** Windows 11, plan de energía "Equilibrado", conectado a la corriente.
- **JVM:** OpenJDK 21.0.13 (Microsoft).
- **Código:** commit `8cd163b`. La re-ejecución de 1080p usó además la opción `--cooldown-ms`,
  que en ese momento aún no estaba commiteada (se commiteó justo después; no cambia el render).

## 3. Diseño de escenas (D-025)

| Escena | Contenido | Distribución del costo |
|---|---|---|
| balanced | 85 esferas (rejilla 12×7 + muro), 2 luces | Uniforme |
| unbalanced | 102 esferas espejo/oro en la franja inferior, 4 luces, cielo vacío arriba | Concentrada en la franja inferior |
| stress | 241 esferas aleatorias reflectantes, 3 luces, muro | Alta y bastante uniforme |

## 4. Experimentos ejecutados

| Id | Objetivo | Matriz | Configuraciones |
|---|---|---|---|
| E1 | Escalabilidad por estrategia | 3 escenas × {static-block, dynamic c=1, guided c=1, forkjoin c=1} × p ∈ {1, 2, 4, 8, 10, 16} + secuencial, a 1280×720 | 75 |
| E2 | Efecto del chunk | {balanced, unbalanced} × {static-cyclic, dynamic, guided} × c ∈ {1, 4, 8, 16, 32}, p = 16, a 1280×720 (+ static-block y secuencial) | 34 |
| E3 | Efecto de la resolución | stress × {secuencial, static-block, dynamic} × {640×480, 1280×720, 1920×1080}, p = 16 | 9 |
| E4 | Carga sostenida (observación, §6) | stress 1280×720, dynamic, p = 16, 30 repeticiones seguidas | 1 |

No se ejecutó la matriz cartesiana completa (estrategia × hilos × chunk × resolución), sino estos
cortes. Las configuraciones repetidas entre experimentos se combinan con la mediana de sus
medianas.

## 5. Resultados

### 5.1 E1: escalabilidad (1280×720), speedup (eficiencia)

| Escena | Estrategia | p = 2 | p = 4 | p = 8 | p = 10 | p = 16 | Desbalance p = 16 |
|---|---|---|---|---|---|---|---|
| balanced | static-block | 1.95 | 3.79 | 5.64 | 6.09 | 7.63 (0.48) | 1.09 |
| | dynamic | 1.93 | 3.80 | **6.55** | **7.00** | **8.15** (0.51) | 1.00 |
| | guided | 1.94 | 3.75 | 5.87 | 6.50 | 8.11 (0.51) | 1.01 |
| | forkjoin | 1.99 | 4.12 | 5.74 | 6.29 | 7.16 (0.45) | 1.05 |
| stress | static-block | 2.01 | 3.68 | 5.86 | 6.34 | 7.27 (0.45) | 1.10 |
| | dynamic | 2.00 | 3.96 | **6.55** | **6.99** | **7.80** (0.49) | 1.00 |
| | guided | 2.00 | 4.02 | 6.22 | 6.97 | 7.57 (0.47) | 1.01 |
| | forkjoin | 2.00 | 4.02 | 6.10 | 6.92 | 7.51 (0.47) | 1.06 |
| unbalanced | static-block | **1.20** | **1.78** | **3.14** | **3.87** | **5.44** (0.34) | **2.10** |
| | dynamic | 2.03 | 3.97 | 6.34 | 7.05 | **8.11** (0.51) | 1.01 |
| | guided | 2.03 | 3.73 | 6.02 | 7.03 | 7.39 (0.46) | 1.03 |
| | forkjoin | 2.03 | 4.09 | 6.98 | 6.55 | 7.61 (0.48) | 1.11 |

T_s: balanced 794 ms, stress 2404 ms, unbalanced 488 ms. Gráficos: `speedup.png`,
`efficiency.png`, `imbalance.png`.

**Overhead del framework (p = 1 frente a secuencial):** entre −1,8 % y +1,4 % en las 12
combinaciones. Está dentro del ruido de medición (desviación típica de ~1 %), así que el costo de
ejecutar a través de un pool con 1 hilo **no es medible** con este grano de tile.

### 5.2 E2: chunk (p = 16, 1280×720), tiempo mediano en ms

| Escena | Estrategia | c = 1 | c = 4 | c = 8 | c = 16 | c = 32 |
|---|---|---|---|---|---|---|
| balanced | static-cyclic | 102.6 | 100.4 | 103.4 | 114.4 | 105.8 |
| | dynamic | **97.5** | 100.9 | 99.1 | 102.1 | 109.5 |
| | guided | 98.0 | 101.8 | 104.9 | 99.7 | 105.5 |
| | static-block (referencia) | 104.1 | | | | |
| unbalanced | static-cyclic | 63.9 | 71.5 | 76.0 | 66.6 | 66.9 |
| | dynamic | **60.2** | 61.8 | 64.1 | 63.0 | 65.2 |
| | guided | 66.1 | 66.0 | 68.2 | 70.2 | 69.2 |
| | static-block (referencia) | 89.8 | | | | |

Gráfico: `chunk_sweep.png`.

### 5.3 E3: resolución (stress, p = 16)

| Resolución | T_s (ms) | static-block: S / Mpx/s | dynamic: S / Mpx/s |
|---|---|---|---|
| 640×480 | 827 | 7.23 / 2.68 | 7.77 / 2.89 |
| 1280×720 | 2404 | 7.27 / 2.79 | 7.80 / 2.99 |
| 1920×1080 (*) | 5450 | 7.85 / 2.99 | 8.15 / 3.10 |

(*) Medido con 5 s de pausa entre repeticiones (ver §6). Throughput secuencial: 0,37–0,38 Mpx/s.

## 6. Hallazgo: reducción de frecuencia bajo carga sostenida en todos los núcleos (E4, D-028)

En la primera ejecución, las configuraciones paralelas de 1080p dieron speedup ≈ 1. Se investigó
de forma aislada:

| Hipótesis | Prueba | Resultado |
|---|---|---|
| Efecto de la ejecución previa (~10 min de carga) | Reproducir aislado | Se reproduce → descartada |
| Pausas de GC | `-Xlog:gc` | 24 pausas *young* de ~2 ms, ninguna Full GC → descartada |
| Time-to-safepoint | `-Xlog:safepoint` | Alcanzar el safepoint < 1 ms → descartada |
| Tamaño del heap | `-Xmx4g` | Igual → descartada |
| Deoptimización del JIT | `-Xlog:deoptimization` | Sin deoptimizaciones durante la medición → descartada |
| Duración de la carga, no resolución | 720p, 30 repeticiones seguidas | **Confirmada** |

E4 (`docs/results/sustained_load_stress720_dynamic16.csv`): las repeticiones 1–5 tardan 321–330
ms. Desde la 6.ª (≈ 2,6 s de carga en todos los núcleos), **~2100–2400 ms, unas 7 veces más
lento**, sin recuperarse. En las series afectadas, todos los workers se ralentizaron por igual
(desbalance ≈ 1,00). El render secuencial sostenido (5 × 5,4 s en un núcleo) **no** se degrada.

**Interpretación:** el comportamiento corresponde a un límite de potencia o temperatura de la
plataforma del portátil con carga en todos los núcleos. No se midió la frecuencia directamente
(el contador de Windows no estuvo disponible), por lo que la causa exacta dentro del hardware no
está verificada.

**Impacto y tratamiento:**
- **E1 y E2 no se vieron afectadas.** Cada JVM sostiene la carga en todos los núcleos ≲ 2,5 s y
  las 115 series restantes son estables (max/min ≤ 1,26).
- **Las 3 series de 1080p se repitieron** con `--cooldown-ms 5000`. Las nuevas son estables (CV
  ≤ 1,6 %). Las originales quedan registradas como reemplazadas en `summary.md` y en
  `raw.before-migration.csv`.
- **Lo que se mide es rendimiento de ráfaga**, no sostenido. En este equipo, una carga paralela
  larga rendiría mucho menos de lo que indican E1–E3.

## 7. Análisis: respuesta a la pregunta de investigación

**1. Con carga uniforme (balanced, stress), todas las estrategias rinden parecido.**
- Hasta p = 4 la escalabilidad es casi lineal (E ≥ 0,92) para todas.
- Con p = 16, dynamic y guided están a la cabeza (7,6–8,2×), seguidas de forkjoin
  (7,2–7,5×) y static-block (7,3–7,6×). La diferencia entre la mejor y la peor es del 7–14 %.
- El costo de coordinación de la estrategia dinámica no penaliza: con chunk = 1 hay 3600
  operaciones atómicas por render, pero cada tile cuesta ~0,2–0,7 ms de cómputo.

**2. Con carga heterogénea (unbalanced), el reparto estático por bloques contiguos fracasa.**
- Su speedup es de 1,20 con p = 2, 1,78 con p = 4 y 5,44 con p = 16, frente a 2,03, 3,97 y
  8,11 de dynamic.
- El desbalance medido (1,7–2,3) explica la diferencia: los workers que reciben la franja
  inferior trabajan unas 2 veces más que la media, y el render espera al más lento.
- Las estrategias adaptativas (dynamic, guided, forkjoin) mantienen un desbalance de 1,00–1,11 y
  speedups equivalentes a los de la escena uniforme.

**3. El problema no es "estático" en sí, sino el reparto contiguo.**
- La estática **cíclica** con chunk 1 (63,9 ms) queda a un 6 % de dynamic (60,2 ms) en
  unbalanced: al intercalar tiles, cada worker recibe una porción de la franja cara.
- Con chunks medianos (4–8) la cíclica empeora (71–76 ms). Explicación probable, no verificada: con
  chunks mayores cada worker recibe pocos chunks de la franja cara (del orden de 10), y la
  diferencia de uno solo ya supone ~10 % de desbalance (medido: 1,09–1,11).

**4. Chunk en la dinámica: más pequeño es mejor, o igual, con este grano.**
- Con p = 16, dynamic pasa de 60 ms (c = 1) a 65 ms (c = 32) en unbalanced, y de 97 a 110 ms en
  balanced.
- El desbalance crece con el chunk (de 1,004 a 1,04–1,11) porque los últimos chunks dejan
  hilos ociosos al final.
- Con tiles de 16×16 el overhead de coordinación nunca domina en el rango probado.

**5. Guided no mejora a dynamic aquí.**
- Sus primeros chunks son grandes (~n/p tiles contiguos), lo que reintroduce parte del problema
  del reparto contiguo en unbalanced (66–70 frente a 60–65 ms).
- Su ventaja teórica (menos coordinación) no aporta, porque la coordinación ya es barata.

**6. Escalabilidad limitada por el hardware, no por la estrategia.**
- Ninguna estrategia supera ~8,2× con 16 hilos lógicos. La eficiencia cae de forma pronunciada a
  partir de p = 8 incluso con desbalance ≈ 1,00, así que la causa no es el reparto.
- El techo es coherente con la CPU: 6 núcleos P + 4 E, y los hilos 11–16 son hiperhilos.
- Hay otros factores posibles: la menor frecuencia turbo con más núcleos activos y la presión de
  asignación de memoria (`Vec3` inmutable).
- No se aislaron experimentalmente (no se fijaron hilos a núcleos ni se midió la frecuencia).

**7. El reparto estático también se resiente algo con carga uniforme a partir de p = 8.**
- En balanced, static-block tiene un desbalance de 1,16 con p = 8 frente a 1,00 de dynamic.
- Es coherente con la CPU híbrida: con más de 6 hilos, algunos corren en núcleos E más lentos y
  el reparto fijo no puede compensarlo.
- Es una hipótesis compatible con los datos, no verificada (requeriría fijar hilos a núcleos).

**8. La resolución apenas cambia el speedup** (stress, p = 16: dynamic 7,8–8,2×). El trabajo
por tile domina y el número de tiles es grande en los tres casos (1200–8160).

**Conclusión:**
- Con carga homogénea, la estrategia importa poco y gana levemente la dinámica.
- Con carga heterogénea, importa mucho: el reparto estático contiguo pierde un 33 % de speedup
  con p = 16 y más de la mitad con p ≤ 4.
- Cualquier mecanismo adaptativo o intercalado recupera el rendimiento. La dinámica con chunk
  pequeño fue la más robusta en todos los casos medidos.

**Sobre ForkJoin:** su métrica de desbalance no es del todo comparable con la de las demás. Puede
registrar hilos de compensación con poco tiempo ocupado (D-024), lo que eleva max/media, por
ejemplo a 1,39 con p = 4 en balanced aunque su speedup fue 4,12. Los valores de eficiencia
levemente > 1 (≤ 1,03) con p ≤ 4 están dentro del ruido.

## 8. Limitaciones

- Una sola máquina, portátil, con CPU híbrida y reducción de frecuencia bajo carga sostenida
  (§6). Los resultados son de **ráfaga**.
- No se fijaron hilos a núcleos ni se midió la frecuencia. Las explicaciones sobre núcleos P/E y
  turbo son hipótesis compatibles con los datos.
- Escenas sintéticas; sin estructura de aceleración (intersección lineal en el número de
  esferas); sin antialiasing.
- 5 repeticiones por configuración. Diferencias < ~5 % entre estrategias no deben considerarse
  significativas.
- No se ejecutó la matriz cartesiana completa (§4).
- `Vec3` inmutable genera muchas asignaciones. No se evaluó una versión optimizada.

## 9. Reproducción

```sh
mvn clean package
python scripts/run_benchmarks.py --out output/benchmarks/mi-run                      # E1–E3 (~12 min)
python scripts/run_benchmarks.py --experiments E3 --only-res 1920x1080 \
       --cooldown-ms 5000 --out output/benchmarks/mi-run                             # 1080p con pausa
python scripts/run_benchmarks.py --quick                                             # humo (~30 s)
```
