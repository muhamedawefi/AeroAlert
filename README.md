# AeroAlert

Android alert app for a satellite wildfire-detection system.
University mobile-app mini project, ENET'Com.

A ResUNet segmentation network runs on my own FPGA NPU (HLS). AeroAlert receives
the detections, lists them, plots them on a satellite map, and lets the user
navigate to the fire.

## Screenshots
| List | Map | Detail |
|---|---|---|
| ![](screenshots/1_list.png) | ![](screenshots/2_map.png) | ![](screenshots/3_detail.png) |

## Features
- Alert feed, newest first, CRITICAL alerts highlighted
- Map screen: satellite imagery, monitored-area footprint, detection pins
- Detail screen: confidence, coordinates, timestamp, segmentation mask
- "Open map" button hands the location to Google Maps or the browser
- Automatic fallback to bundled real NPU frames when no link is available

## Architecture
```
NPU output (npu_out.bin) -> bridge.py (ground-station stand-in)
   -> WebSocket (JSON + PNG mask) -> WebSocketSource
   -> FeedViewModel (StateFlow) -> list / map / detail UI
```
`TelemetrySource` is an interface, so the transport (WebSocket, saved frames,
simulation) can be swapped without touching the UI.

## Install
Copy `AeroAlert.apk` to an Android phone (Android 7.0+) and open it.
Allow "install unknown apps" if asked. The app works standalone: with no
bridge reachable it replays real NPU frames saved in `app/src/main/assets/`.
The map needs internet.

## Live mode (optional)
1. `pip install websockets pillow numpy`
2. From `tools/`:
   `python bridge.py --dir tile1 --bounds 36.70 36.90 10.10 10.40`
3. Run the app in the Android emulator (it reaches the PC at `10.0.2.2:8765`).
   On a real phone, change the IP in `FeedViewModel.kt` to your PC's LAN IP
   (same Wi-Fi, allow port 8765 in the firewall).

## Honest limitations
- The satellite link is simulated: the bridge replays real NPU outputs over the
  same protocol a real link would use. Alerts repeat every 3 s for demo purposes.
- Confidence is the mean fire probability over pixels above 0.5. Offline IoU
  against the ONNX reference is validation of the NPU, not field accuracy.
- Footprint bounds are hardcoded to the demo tile.
- A real deployment would need TLS, authentication and push notifications.

## Tech
Kotlin, ViewBinding, ViewModel + StateFlow, RecyclerView/ListAdapter,
OkHttp WebSocket, osmdroid with Esri World Imagery tiles.

Author: Mohamed Awefi Salhi, mohamed.awefisalhi@enetcom.u-sfax.tn