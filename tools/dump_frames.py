import asyncio, websockets

async def main():
    async with websockets.connect("ws://127.0.0.1:8765") as ws:
        with open("frames.jsonl", "w", encoding="utf-8") as f:
            for _ in range(3):
                f.write((await ws.recv()).strip() + "\n")

asyncio.run(main())