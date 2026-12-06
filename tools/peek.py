import asyncio, json, websockets

async def main():
    async with websockets.connect("ws://127.0.0.1:8765") as ws:
        while True:
            d = json.loads(await ws.recv())
            d["mask"] = f"<{len(d.get('mask',''))} chars>"
            print(d)

asyncio.run(main())