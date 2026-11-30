#!/usr/bin/env python3
"""
PRTE - ejecución y análisis de experimentos de rendimiento.

Lanza una JVM nueva por configuración (D-012) ejecutando `prte bench`, que agrega una fila al
CSV crudo. Luego calcula speedup, eficiencia y overhead respecto de la estrategia secuencial
de la misma escena/resolución, y genera tablas Markdown y gráficos PNG.

Uso (desde la raíz del repositorio, con el JAR ya compilado: `mvn package`):
    python scripts/run_benchmarks.py                 # matriz completa (E1, E2, E3)
    python scripts/run_benchmarks.py --quick         # prueba rápida de humo (minutos)
    python scripts/run_benchmarks.py --experiments E1,E2
    python scripts/run_benchmarks.py --analyze-only  # solo re-analiza el CSV existente

Salidas en output/benchmarks/<run>/ : raw.csv, metadata.json, summary.csv, summary.md, *.png
"""
from __future__ import annotations

import argparse
import csv
import datetime as dt
import json
import os
import platform
import statistics
import subprocess
import sys
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
JAR = ROOT / "target" / "prte-0.1.0-SNAPSHOT.jar"
JVM_OPTS = ["-Xms1g", "-Xmx1g", "-XX:+UseG1GC"]

THREADS = [1, 2, 4, 8, 10, 16]
# Serie inestable: max/min de sus repeticiones por encima de este umbral (p. ej. por reduccion de
# frecuencia de la plataforma bajo carga sostenida, D-028). Se excluye del analisis y se informa.
UNSTABLE_RATIO = 1.5
CHUNKS = [1, 4, 8, 16, 32]

# Paleta categórica validada (dataviz, modo claro) y marcador por estrategia (codificación secundaria).
STYLE = {
    "static-block": ("#257de0", "o"),
    "dynamic": ("#f47230", "s"),
    "guided": ("#00b894", "^"),
    "forkjoin": ("#f2a600", "D"),
    "static-cyclic": ("#ee7fac", "v"),
}


def experiments(quick: bool) -> dict[str, list[dict]]:
    """Define la matriz. Cada config: scene, width, height, strategy, threads, chunk (None = defecto)."""
    res_main = (640, 360) if quick else (1280, 720)
    threads = [1, 2, 4] if quick else THREADS
    scenes = ["balanced", "unbalanced"] if quick else ["balanced", "unbalanced", "stress"]
    e1, e2, e3 = [], [], []
    for s in scenes:
        e1.append(cfg(s, res_main, "sequential", None, None))
        for strat in ["static", "dynamic", "guided", "forkjoin"]:
            for p in threads:
                e1.append(cfg(s, res_main, strat, p, None))
    p_chunk = 4 if quick else 16
    for s in ["balanced", "unbalanced"]:
        e2.append(cfg(s, res_main, "sequential", None, None))
        e2.append(cfg(s, res_main, "static", p_chunk, None))
        for c in ([1, 8] if quick else CHUNKS):
            for strat in ["static", "dynamic", "guided"]:
                e2.append(cfg(s, res_main, strat, p_chunk, c))
    resolutions = [(320, 240), (640, 360)] if quick else [(640, 480), (1280, 720), (1920, 1080)]
    p_res = 4 if quick else 16
    for r in resolutions:
        e3.append(cfg("stress" if not quick else "balanced", r, "sequential", None, None))
        e3.append(cfg("stress" if not quick else "balanced", r, "static", p_res, None))
        e3.append(cfg("stress" if not quick else "balanced", r, "dynamic", p_res, None))
    return {"E1": e1, "E2": e2, "E3": e3}


def cfg(scene, res, strategy, threads, chunk):
    return {"scene": scene, "width": res[0], "height": res[1], "strategy": strategy,
            "threads": threads, "chunk": chunk}


def run_config(c: dict, raw_csv: Path, warmup: int, reps: int, verify: bool, cooldown_ms: int) -> None:
    cmd = ["java", *JVM_OPTS, "-jar", str(JAR), "bench",
           "--scene", str(ROOT / "scenes" / f"{c['scene']}.scene"),
           "--width", str(c["width"]), "--height", str(c["height"]),
           "--strategy", c["strategy"], "--warmup", str(warmup), "--reps", str(reps),
           "--csv", str(raw_csv), "--cooldown-ms", str(cooldown_ms)]
    if c["threads"] is not None:
        cmd += ["--threads", str(c["threads"])]
    if c["chunk"] is not None:
        cmd += ["--chunk", str(c["chunk"])]
    if verify and c["strategy"] != "sequential":
        cmd.append("--verify")
    proc = subprocess.run(cmd, capture_output=True, text=True, cwd=ROOT)
    if proc.returncode != 0:
        sys.stderr.write(proc.stdout + proc.stderr)
        raise SystemExit(f"Fallo la configuracion {c} (codigo {proc.returncode})")
    median = next((l for l in proc.stdout.splitlines() if l.startswith("Tiempo")), "").strip()
    print(f"    {median}")


def git_commit() -> str:
    try:
        return subprocess.run(["git", "rev-parse", "--short", "HEAD"], capture_output=True, text=True,
                              cwd=ROOT, check=True).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return "desconocido"


def java_version() -> str:
    try:
        out = subprocess.run(["java", "-version"], capture_output=True, text=True)
        return (out.stderr or out.stdout).splitlines()[0]
    except OSError:
        return "desconocido"


# ----------------------------------------------------------------------------- análisis

def load_rows(raw_csv: Path) -> list[dict]:
    with raw_csv.open(encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    for r in rows:
        for k in ["width", "height", "threads", "chunk", "reps", "warmup", "depth", "tile"]:
            r[k] = int(r[k])
        for k in ["median_ms", "mean_ms", "stddev_ms", "min_ms", "max_ms", "mpx_per_s",
                  "imbalance_median", "imbalance_max"]:
            r[k] = float(r[k])
    return rows


def stability(r: dict) -> float:
    t = [float(x) for x in r["times_ms"].split(";")]
    return max(t) / min(t)


def analyze(rows: list[dict]) -> tuple[list[dict], list[dict]]:
    """Agrega speedup, eficiencia y overhead. Baseline: sequential con misma escena/res/depth/tile.
    Si una configuración se repitió (varios experimentos), se usa la mediana de sus medianas.
    Las series inestables (max/min > UNSTABLE_RATIO) se excluyen y se devuelven aparte."""
    def cfg_key(r):
        return (r["scene"], r["width"], r["height"], r["depth"], r["tile"], r["strategy"], r["threads"], r["chunk"])

    # Una configuración repetida con pausa (cooldown_ms > 0) reemplaza a sus series sin pausa:
    # la repetición se hizo precisamente porque aquellas se midieron bajo reducción de frecuencia.
    with_cooldown = {cfg_key(r) for r in rows if int(r.get("cooldown_ms") or 0) > 0}
    unstable = []
    for r in rows:
        if cfg_key(r) in with_cooldown and int(r.get("cooldown_ms") or 0) == 0:
            unstable.append(r)
        elif stability(r) > UNSTABLE_RATIO:
            unstable.append(r)
    rows = [r for r in rows if not any(r is u for u in unstable)]
    groups = defaultdict(list)
    for r in rows:
        key = (r["scene"], r["width"], r["height"], r["depth"], r["tile"], r["strategy"], r["threads"], r["chunk"])
        groups[key].append(r)
    merged = []
    for key, rs in groups.items():
        base = dict(rs[0])
        base["median_ms"] = statistics.median(x["median_ms"] for x in rs)
        base["stddev_ms"] = statistics.median(x["stddev_ms"] for x in rs)
        base["imbalance_median"] = statistics.median(x["imbalance_median"] for x in rs)
        base["n_series"] = len(rs)
        merged.append(base)
    seq = {(r["scene"], r["width"], r["height"], r["depth"], r["tile"]): r["median_ms"]
           for r in merged if r["strategy"] == "sequential"}
    for r in merged:
        ts = seq.get((r["scene"], r["width"], r["height"], r["depth"], r["tile"]))
        p = r["threads"]
        if ts is None:
            r["speedup"] = r["efficiency"] = r["overhead_rel"] = None
            continue
        r["speedup"] = ts / r["median_ms"]
        r["efficiency"] = r["speedup"] / p
        r["overhead_rel"] = (p * r["median_ms"] - ts) / ts
    merged.sort(key=lambda r: (r["scene"], r["width"] * r["height"], r["strategy"], r["threads"], r["chunk"]))
    return merged, unstable


def label(r: dict) -> str:
    s = r["strategy"]
    if s == "static-cyclic":
        return f"static-cyclic(c={r['chunk']})"
    if s in ("dynamic", "guided", "forkjoin"):
        return f"{s}(c={r['chunk']})"
    return s


def write_summary(summary: list[dict], unstable: list[dict], out_dir: Path) -> None:
    cols = ["scene", "width", "height", "strategy", "threads", "chunk", "median_ms", "stddev_ms",
            "speedup", "efficiency", "overhead_rel", "mpx_per_s", "imbalance_median"]
    with (out_dir / "summary.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(cols)
        for r in summary:
            w.writerow([fmt(r.get(c)) for c in cols])

    lines = ["# Resumen de resultados", ""]
    by_scene_res = defaultdict(list)
    for r in summary:
        by_scene_res[(r["scene"], r["width"], r["height"])].append(r)
    for (scene, w_, h_), rs in sorted(by_scene_res.items(), key=lambda kv: (kv[0][0], kv[0][1] * kv[0][2])):
        lines += [f"## {scene} — {w_}×{h_}", "",
                  "| estrategia | hilos | chunk | mediana ms | desv ms | speedup | eficiencia | desbalance |",
                  "|---|---:|---:|---:|---:|---:|---:|---:|"]
        for r in rs:
            lines.append(f"| {r['strategy']} | {r['threads']} | {r['chunk'] if r['chunk'] else '—'} | "
                         f"{r['median_ms']:.1f} | {r['stddev_ms']:.1f} | {fmt(r['speedup'], 2)} | "
                         f"{fmt(r['efficiency'], 2)} | {r['imbalance_median']:.3f} |")
        lines.append("")
    if unstable:
        lines += ["## Series excluidas", "",
                  f"Inestables (max/min de las repeticiones > {UNSTABLE_RATIO}) o reemplazadas por una "
                  "repetición con pausa entre repeticiones (ver D-028).", "",
                  "| escena | resolución | estrategia | hilos | pausa ms | tiempos ms |", "|---|---|---|---:|---:|---|"]
        for r in unstable:
            lines.append(f"| {r['scene']} | {r['width']}×{r['height']} | {r['strategy']} | {r['threads']} | "
                         f"{r.get('cooldown_ms', '0')} | {r['times_ms'].replace(';', ' ')} |")
        lines.append("")
    (out_dir / "summary.md").write_text("\n".join(lines), encoding="utf-8")


def fmt(v, nd=3):
    if v is None:
        return ""
    if isinstance(v, float):
        return f"{v:.{nd}f}"
    return str(v)


def plot(summary: list[dict], out_dir: Path) -> list[Path]:
    try:
        import matplotlib
        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
    except ImportError:
        print("matplotlib no disponible: se omiten los graficos")
        return []

    plt.rcParams.update({"font.size": 10, "axes.edgecolor": "#9c9c9c", "axes.labelcolor": "#333333",
                         "xtick.color": "#555555", "ytick.color": "#555555", "axes.spines.top": False,
                         "axes.spines.right": False, "axes.grid": True, "grid.color": "#e6e6e6",
                         "grid.linewidth": 0.8, "legend.frameon": False})
    files = []

    def style(strategy):
        return STYLE.get(strategy, ("#666666", "x"))

    # --- Escalabilidad: speedup y desbalance vs hilos (E1: chunk por defecto / bloques)
    scal = [r for r in summary if r["strategy"] != "sequential" and r["speedup"] is not None
            and r["chunk"] in (0, 1) and not (r["strategy"] == "static-cyclic")]
    scenes = sorted({r["scene"] for r in scal})
    resolutions = defaultdict(set)
    for r in scal:
        resolutions[r["scene"]].add((r["width"], r["height"]))
    main_res = {s: max(resolutions[s], key=lambda wh: sum(1 for r in scal if r["scene"] == s
                                                          and (r["width"], r["height"]) == wh)) for s in scenes}
    for metric, ylabel, fname, ideal in [("speedup", "Speedup S(p) = Ts / Tp", "speedup.png", True),
                                         ("efficiency", "Eficiencia E(p) = S(p) / p", "efficiency.png", False),
                                         ("imbalance_median", "Desbalance (max / media del tiempo ocupado)",
                                          "imbalance.png", False)]:
        fig, axes = plt.subplots(1, len(scenes), figsize=(4.6 * len(scenes), 3.8), sharey=True, squeeze=False)
        for ax, s in zip(axes[0], scenes):
            rs = [r for r in scal if r["scene"] == s and (r["width"], r["height"]) == main_res[s]]
            ps = sorted({r["threads"] for r in rs})
            if ideal and ps:
                ax.plot(ps, ps, color="#bdbdbd", linewidth=1.2, linestyle="--", label="ideal (S = p)")
            for strat in ["static-block", "dynamic", "guided", "forkjoin"]:
                pts = sorted((r["threads"], r[metric]) for r in rs if r["strategy"] == strat)
                if not pts:
                    continue
                color, marker = style(strat)
                ax.plot([x for x, _ in pts], [y for _, y in pts], color=color, marker=marker,
                        markersize=7, linewidth=2, label=strat, markeredgecolor="white", markeredgewidth=1.2)
            w_, h_ = main_res[s]
            ax.set_title(f"{s} ({w_}×{h_})", fontsize=11, color="#222222")
            ax.set_xlabel("Hilos (p)")
            ax.set_xticks(ps)
        axes[0][0].set_ylabel(ylabel)
        handles, labels = axes[0][0].get_legend_handles_labels()
        fig.legend(handles, labels, loc="upper center", ncol=len(labels), bbox_to_anchor=(0.5, 1.02))
        fig.tight_layout(rect=(0, 0, 1, 0.92))
        path = out_dir / fname
        fig.savefig(path, dpi=150)
        plt.close(fig)
        files.append(path)

    # --- Barrido de chunk (E2): tiempo vs chunk a p fijo
    chunk_rows = [r for r in summary if r["strategy"] in ("static-cyclic", "dynamic", "guided")
                  and r["threads"] > 1 and r["chunk"] >= 1]
    sweep_threads = max((r["threads"] for r in chunk_rows), default=None)
    if sweep_threads:
        chunk_rows = [r for r in chunk_rows if r["threads"] == sweep_threads]
        # Solo escenas/resoluciones con un barrido real (>= 2 valores de chunk).
        chunks_by = defaultdict(set)
        for r in chunk_rows:
            chunks_by[(r["scene"], r["width"], r["height"])].add(r["chunk"])
        swept = {k for k, v in chunks_by.items() if len(v) >= 2}
        chunk_rows = [r for r in chunk_rows if (r["scene"], r["width"], r["height"]) in swept]
        c_scenes = sorted({r["scene"] for r in chunk_rows})
        fig, axes = plt.subplots(1, len(c_scenes), figsize=(4.8 * len(c_scenes), 3.8), squeeze=False)
        for ax, s in zip(axes[0], c_scenes):
            rs = [r for r in chunk_rows if r["scene"] == s]
            for strat in ["static-cyclic", "dynamic", "guided"]:
                pts = sorted((r["chunk"], r["median_ms"]) for r in rs if r["strategy"] == strat)
                if len({c for c, _ in pts}) < 2:
                    continue
                color, marker = style(strat)
                ax.plot([x for x, _ in pts], [y for _, y in pts], color=color, marker=marker, markersize=7,
                        linewidth=2, label=strat, markeredgecolor="white", markeredgewidth=1.2)
            block = [r for r in summary if r["scene"] == s and r["strategy"] == "static-block"
                     and r["threads"] == sweep_threads and (r["width"], r["height"]) == (rs[0]["width"], rs[0]["height"])]
            if block:
                ax.axhline(block[0]["median_ms"], color=STYLE["static-block"][0], linewidth=1.5, linestyle=":",
                           label="static-block")
            ax.set_xscale("log", base=2)
            ax.set_xticks(sorted({r["chunk"] for r in rs}))
            ax.get_xaxis().set_major_formatter(matplotlib.ticker.ScalarFormatter())
            ax.set_ylim(bottom=0)
            ax.set_title(f"{s} ({rs[0]['width']}×{rs[0]['height']}), p = {sweep_threads}", fontsize=11, color="#222222")
            ax.set_xlabel("Chunk (tiles por asignación)")
        axes[0][0].set_ylabel("Tiempo mediano (ms)")
        handles, labels = axes[0][0].get_legend_handles_labels()
        fig.legend(handles, labels, loc="upper center", ncol=len(labels), bbox_to_anchor=(0.5, 1.02))
        fig.tight_layout(rect=(0, 0, 1, 0.92))
        path = out_dir / "chunk_sweep.png"
        fig.savefig(path, dpi=150)
        plt.close(fig)
        files.append(path)
    return files


# ----------------------------------------------------------------------------- main

def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--quick", action="store_true", help="matriz reducida para prueba de humo")
    ap.add_argument("--experiments", default="E1,E2,E3", help="subconjunto, p. ej. E1,E3")
    ap.add_argument("--warmup", type=int, default=3)
    ap.add_argument("--reps", type=int, default=5)
    ap.add_argument("--no-verify", action="store_true", help="no comparar cada imagen con la secuencial")
    ap.add_argument("--out", type=Path, default=None, help="directorio de salida")
    ap.add_argument("--analyze-only", action="store_true", help="re-analiza el raw.csv de --out")
    ap.add_argument("--cooldown-ms", type=int, default=0, help="pausa antes de cada repeticion medida")
    ap.add_argument("--only-res", default=None, help="solo configuraciones con esta resolucion, p. ej. 1920x1080")
    args = ap.parse_args()

    out_dir = args.out or (ROOT / "output" / "benchmarks" /
                           (("quick-" if args.quick else "run-") + dt.datetime.now().strftime("%Y%m%d-%H%M%S")))
    out_dir.mkdir(parents=True, exist_ok=True)
    raw_csv = out_dir / "raw.csv"

    if not args.analyze_only:
        if not JAR.exists():
            raise SystemExit(f"No existe {JAR}. Ejecuta primero: mvn package")
        matrix = experiments(args.quick)
        selected = [e.strip() for e in args.experiments.split(",") if e.strip()]
        meta = {
            "date": dt.datetime.now().isoformat(timespec="seconds"), "git_commit": git_commit(),
            "java": java_version(), "jvm_opts": JVM_OPTS, "warmup": args.warmup, "reps": args.reps,
            "verify": not args.no_verify, "experiments": selected, "quick": args.quick,
            "cooldown_ms": args.cooldown_ms, "only_res": args.only_res,
            "platform": platform.platform(), "processor": platform.processor(), "cpu_count": os.cpu_count(),
        }
        if args.only_res:
            w_, h_ = (int(x) for x in args.only_res.lower().split("x"))
            matrix = {e: [c for c in cs if (c["width"], c["height"]) == (w_, h_)] for e, cs in matrix.items()}
        meta_name = "metadata.json"
        if (out_dir / "metadata.json").exists():
            meta_name = "metadata-" + dt.datetime.now().strftime("%H%M%S") + ".json"
        (out_dir / meta_name).write_text(json.dumps(meta, indent=2), encoding="utf-8")
        total = sum(len(matrix[e]) for e in selected)
        k = 0
        for e in selected:
            for c in matrix[e]:
                k += 1
                print(f"[{k}/{total}] {e} {c['scene']} {c['width']}x{c['height']} {c['strategy']} "
                      f"p={c['threads'] or 1} chunk={c['chunk'] if c['chunk'] is not None else 'defecto'}")
                run_config(c, raw_csv, args.warmup, args.reps, not args.no_verify, args.cooldown_ms)

    if not raw_csv.exists():
        raise SystemExit(f"No existe {raw_csv}")
    summary, unstable = analyze(load_rows(raw_csv))
    write_summary(summary, unstable, out_dir)
    for r in unstable:
        print(f"  [excluida: inestable o reemplazada] {r['scene']} {r['width']}x{r['height']} {r['strategy']} p={r['threads']}: {r['times_ms']}")
    charts = plot(summary, out_dir)
    print(f"\nResultados en {out_dir}")
    for p in ["raw.csv", "summary.csv", "summary.md"] + [c.name for c in charts]:
        print(f"  - {p}")


if __name__ == "__main__":
    main()
