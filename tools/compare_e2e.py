#!/usr/bin/env python3
"""
compare_e2e.py -- visualise tb_resunet_e2e results (same spirit as your old decoder compare script).

Inputs (all in the golden folder you gave to export_for_npu.py / the TB):
    npu_out.bin, npu_skip3.bin ... npu_dec2.bin   written by tb_resunet_e2e.cpp
    resunet_layers.hpp                            tells us which golden file is which
    t*.bin                                        onnxruntime golden tensors

Usage:
    python compare_e2e.py --dir C:\\Users\\awefi\\OneDrive\\Desktop\\npu_dev\\resunet_golden1
    python compare_e2e.py --dir ... --ref ddr_blobs_d06\\reference_prob_mask.bin   (256x256 PyTorch probs, optional 2nd reference)
    python compare_e2e.py --dir ... --no-plot

Output logits are compared as probabilities (sigmoid), exactly like your old script,
plus the per-checkpoint error trend, which is what tells you WHERE the NPU goes wrong.
"""
import argparse
import os
import re

import numpy as np

CHECKPOINTS = [   # (tag written by the TB, ONNX node that produces it, label)
    ("skip3", "node_relu_1",   "skip3 relu_1"),
    ("skip2", "node_relu_4",   "skip2 relu_4"),
    ("skip1", "node_relu_7",   "skip1 relu_7"),
    ("bott",  "node_relu_10",  "bottleneck relu_10"),
    ("dec1",  "node_relu_12",  "dec1 relu_12"),
    ("dec2",  "node_relu_14",  "dec2 relu_14"),
    ("out",   "node_conv2d_8", "OUTPUT logits"),
]

ROW = re.compile(
    r'\{(L_\w+),\s*"(.*?)",\s*(\d+),(\d+),(\d+),(\d+),(\d+),(\d+),\s*(\d+),(\d+),(\d+),\s*'
    r'"(.*?)",\s*"(.*?)",\s*"(.*?)",\s*"(.*?)",\s*"(.*?)",\s*(\d+),(\d+)\}')


def parse_layers(path):
    layers = {}
    for line in open(path):
        m = ROW.search(line)
        if m:
            g = m.groups()
            layers[g[1]] = dict(op=g[0], cin=int(g[2]), h=int(g[3]), w=int(g[4]),
                                oc=int(g[8]), oh=int(g[9]), ow=int(g[10]),
                                in0=g[11], out=g[13])
    if not layers:
        raise SystemExit(f"could not parse any layer from {path}")
    return layers


def sigmoid(x):
    return np.where(x >= 0, 1.0 / (1.0 + np.exp(-np.abs(x))), np.exp(-np.abs(x)) / (1.0 + np.exp(-np.abs(x))))


def corr(a, b):
    a, b = a.ravel(), b.ravel()
    if a.std() < 1e-12 or b.std() < 1e-12:
        return float("nan")
    return float(np.corrcoef(a, b)[0, 1])


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dir", required=True)
    ap.add_argument("--ref", help="optional PyTorch prob mask .bin (same HxW) as a second reference")
    ap.add_argument("--no-plot", action="store_true")
    args = ap.parse_args()

    layers = parse_layers(os.path.join(args.dir, "resunet_layers.hpp"))
    final = layers["node_conv2d_8"]
    H, W = final["oh"], final["ow"]

    mine_raw = np.fromfile(os.path.join(args.dir, "npu_out.bin"), dtype=np.float32)
    gold_raw = np.fromfile(os.path.join(args.dir, final["out"]), dtype=np.float32)
    if mine_raw.shape != gold_raw.shape:
        raise SystemExit(f"!! shape mismatch: npu {mine_raw.shape} vs golden {gold_raw.shape}")
    mine, golden = sigmoid(mine_raw), sigmoid(gold_raw)

    print(f"mine   (logits):  {mine_raw.min():.4f} .. {mine_raw.max():.4f}  mean {mine_raw.mean():.4f}")
    print(f"golden (logits):  {gold_raw.min():.4f} .. {gold_raw.max():.4f}  mean {gold_raw.mean():.4f}")
    print(f"mine   (sigmoid): {mine.min():.4f} .. {mine.max():.4f}  mean {mine.mean():.4f}")
    print(f"golden (sigmoid): {golden.min():.4f} .. {golden.max():.4f}  mean {golden.mean():.4f}")

    diff = np.abs(mine - golden)
    print(f"\nCorrelation (prob):   {corr(mine, golden):+.4f}")
    print(f"Correlation (logits): {corr(mine_raw, gold_raw):+.4f}")
    print(f"Max abs diff (prob):  {diff.max():.4f}")
    print(f"Mean abs diff (prob): {diff.mean():.4f}")
    print(f"Logit rel L2 error:   {np.linalg.norm(mine_raw - gold_raw) / (np.linalg.norm(gold_raw) + 1e-12):.4f}")
    print(f"Sign agreement:       {((mine_raw > 0) == (gold_raw > 0)).mean() * 100:.2f}%")

    for thr in (0.3, 0.5, 0.7, 0.9):
        m, g = mine > thr, golden > thr
        if g.sum() == 0:
            print(f"thr {thr}: golden has no pixels above this threshold")
            continue
        inter = int((m & g).sum())
        prec = inter / max(int(m.sum()), 1)
        print(f"thr {thr}: mine={int(m.sum()):5d}  golden={int(g.sum()):5d}  overlap={inter:5d}  "
              f"recall={inter / int(g.sum()):.2f}  precision={prec:.2f}  IoU={inter / max(int((m | g).sum()), 1):.2f}")

    if args.ref:
        r = np.fromfile(args.ref, dtype=np.float32)
        if r.shape == mine.shape:
            print(f"\nvs PyTorch reference: corr={corr(mine, r):+.4f}  max abs diff={np.abs(mine - r).max():.4f}")
        else:
            print(f"\n(--ref has {r.size} values, NPU output has {mine.size}; skipped)")

    # ---------------- orientation test ----------------
    mi, gi = mine.reshape(H, W), golden.reshape(H, W)
    print("\n" + "=" * 60 + "\n  SPATIAL ORIENTATION TEST\n" + "=" * 60)
    for name, a in [("as-is", mi), ("flip H (LR)", np.fliplr(mi)), ("flip V (UD)", np.flipud(mi)),
                    ("flip H+V", np.flipud(np.fliplr(mi))), ("transpose", mi.T), ("rot90 CW", np.rot90(mi, -1)),
                    ("rot90 CCW", np.rot90(mi, 1))]:
        print(f"  {name:<14}{corr(a, gi):+.4f}")

    try:
        from scipy.signal import correlate2d
        xc = correlate2d(gi - gi.mean(), mi - mi.mean(), mode="same")
        py, px = np.unravel_index(np.argmax(xc), xc.shape)
        print(f"\n  best shift: dy={py - H // 2:+d} dx={px - W // 2:+d}   (0,0 = aligned)")
    except ImportError:
        print("\n(scipy not installed - skipping shift test)")

    # ---------------- per-checkpoint trend ----------------
    print("\n" + "=" * 60 + "\n  CHECKPOINT ERROR TREND (rel L2 vs ONNX)\n" + "=" * 60)
    trend = []
    for tag, node, label in CHECKPOINTS:
        p = os.path.join(args.dir, f"npu_{tag}.bin")
        if node not in layers or not os.path.exists(p):
            continue
        a = np.fromfile(p, dtype=np.float32)
        g = np.fromfile(os.path.join(args.dir, layers[node]["out"]), dtype=np.float32)
        if a.shape != g.shape:
            print(f"  {label:<22} size mismatch {a.shape} vs {g.shape}")
            continue
        rel = float(np.linalg.norm(a - g) / (np.linalg.norm(g) + 1e-12))
        trend.append((label, rel))
        print(f"  {label:<22} rel_L2={rel:.5f}  corr={corr(a, g):+.4f}  maxerr={np.abs(a - g).max():.3f}")

    if args.no_plot:
        return
    try:
        import matplotlib
        import matplotlib.pyplot as plt
    except ImportError:
        print("(matplotlib not installed - skipping plot)")
        return

    inp = np.fromfile(os.path.join(args.dir, layers["node_Conv_173"]["in0"]), dtype=np.float32)
    inp = inp.reshape(layers["node_Conv_173"]["h"], layers["node_Conv_173"]["w"], layers["node_Conv_173"]["cin"])

    thr = 0.5
    m, g = mi > thr, gi > thr
    overlay = np.zeros((H, W, 3), dtype=np.float32)
    overlay[m & g] = (0.1, 0.8, 0.1)      # both  (green)
    overlay[m & ~g] = (0.9, 0.2, 0.2)     # NPU only  (red)
    overlay[~m & g] = (0.2, 0.4, 0.95)    # reference only (blue)

    fig, ax = plt.subplots(2, 3, figsize=(18, 10))
    ax[0, 0].imshow(inp[:, :, 0], cmap="gray"); ax[0, 0].set_title("input band 0 (B12)")
    im = ax[0, 1].imshow(gi, cmap="hot", vmin=0, vmax=1); ax[0, 1].set_title("ONNX reference (sigmoid)")
    plt.colorbar(im, ax=ax[0, 1])
    im = ax[0, 2].imshow(mi, cmap="hot", vmin=0, vmax=1); ax[0, 2].set_title("NPU / HLS (sigmoid)")
    plt.colorbar(im, ax=ax[0, 2])
    im = ax[1, 0].imshow(diff.reshape(H, W), cmap="hot"); ax[1, 0].set_title("|diff| (prob)")
    plt.colorbar(im, ax=ax[1, 0])
    ax[1, 1].imshow(overlay); ax[1, 1].set_title(f"thr {thr}: green=both  red=NPU only  blue=ref only")
    if trend:
        labels = [t[0] for t in trend]
        vals = [max(t[1], 1e-6) for t in trend]
        ax[1, 2].bar(range(len(vals)), vals, color=["tab:red" if v > 0.08 else "tab:green" for v in vals])
        ax[1, 2].axhline(0.08, color="k", ls="--", lw=1)
        ax[1, 2].set_yscale("log")
        ax[1, 2].set_xticks(range(len(vals)))
        ax[1, 2].set_xticklabels(labels, rotation=35, ha="right", fontsize=8)
        ax[1, 2].set_title("rel L2 error per checkpoint (dashed = TB tolerance)")
    for a in ax.ravel()[:5]:
        a.set_xticks([]); a.set_yticks([])
    plt.tight_layout()
    png = os.path.join(args.dir, "compare_e2eeee_tiiled_integrated.png")
    plt.savefig(png, dpi=110)
    print(f"\nsaved {png}")
    plt.show()


if __name__ == "__main__":
    main()