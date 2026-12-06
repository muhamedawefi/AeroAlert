import argparse, asyncio, base64, io, json, os, time
import numpy as np
import websockets
from PIL import Image
from compare_e2e import parse_layers, sigmoid

def make_frame(d, idx, bounds, min_ratio):
    layers = parse_layers(os.path.join(d, "resunet_layers.hpp"))
    f = layers["node_conv2d_8"]; H, W = f["oh"], f["ow"]
    logits = np.fromfile(os.path.join(d, "npu_out.bin"), dtype=np.float32)
    p = sigmoid(logits).reshape(H, W)

    mask = p > 0.5
    ratio = float(mask.mean())
    conf = float(p[mask].mean()) if mask.any() else float(p.max())
    fire = ratio >= min_ratio

    rgba = np.zeros((H, W, 4), np.uint8)
    rgba[..., 0] = 255; rgba[..., 1] = 60
    rgba[..., 3] = (np.clip(p, 0, 1) * 190 * (p > 0.3)).astype(np.uint8)
    buf = io.BytesIO(); Image.fromarray(rgba, "RGBA").save(buf, "PNG")

    msg = {
        "id": idx,
        "title": "FIRE DETECTED" if fire else "Routine Scan",
        "severity": "CRITICAL" if fire else "INFO",
        "timestamp": time.strftime("%H:%M:%S"),
        "confidence": conf,
        "description": f"ResUNet on NPU: {ratio*100:.2f}% of tile above 0.5 "
                       f"(max prob {p.max():.2f}).",
        "mask": base64.b64encode(buf.getvalue()).decode(),
    }
    if fire:
        s, n, w, e = bounds           # lat_south lat_north lon_west lon_east
        ys, xs = np.nonzero(mask)
        msg["lat"] = n - ys.mean() / H * (n - s)
        msg["lon"] = w + xs.mean() / W * (e - w)
    else:
        msg["sector"] = os.path.basename(os.path.normpath(d))
    return json.dumps(msg)

async def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dir", nargs="+", required=True)
    ap.add_argument("--bounds", nargs=4, type=float, required=True)
    ap.add_argument("--min-ratio", type=float, default=0.002)
    ap.add_argument("--period", type=float, default=3.0)
    a = ap.parse_args()

    async def handler(ws):
        i = 0
        while True:
            i += 1
            await ws.send(make_frame(a.dir[(i - 1) % len(a.dir)], i, a.bounds, a.min_ratio))
            await asyncio.sleep(a.period)

    async with websockets.serve(handler, "0.0.0.0", 8765):
        print("ws://0.0.0.0:8765  (emulator: ws://10.0.2.2:8765)")
        await asyncio.Future()

asyncio.run(main())