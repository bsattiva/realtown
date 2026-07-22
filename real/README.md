# Real Browser World Draft

Initial Babylon.js browser prototype for a walkable square.

## Run

```bash
npm install
npm run dev -- --port 5174
```

Open:

```text
http://127.0.0.1:5174/
```

## Controls

- Click the canvas to lock the mouse.
- Move with `W/A/S/D`, `X`, or arrow keys.
- Turn with the mouse or `Q`/`E`.

## Current Scene

- One 120m x 120m grass square.
- Two facing rows of four semi-detached house blocks, making sixteen houses total.
- Simple road strip between the two rows, with sidewalks and low curbs.
- Small paved paths from each front door to the sidewalks.
- Low hedges dividing the front garden plots.
- Backyard plots for each house, separated by hedges.
- Wrought-iron-style lamp posts between each pair of buildings.
- Street chunks repeat along the road; the current chunk is detailed, while neighbouring chunks use lightweight preview buildings.
- Distance fog and simple facade panels soften preview chunks so cheap LODs are less visually obvious.
- Perpendicular cross streets mark chunk boundaries so tile transitions read as junctions.
- Junction overlap temporarily promotes neighbouring chunks to detailed mode near crossroads.
- Invisible border colliders around the square.
- First-person camera with gravity and collisions enabled.
- On-screen FPS, active mesh, and mesh-count readout.

## Asset Note

The full `grass_texture_tile.glb` is copied into `public/models`, but the ground uses `grass_tile.png` from that tile for the large plane. Tiling the full blade-geometry GLB over the whole square would be too expensive for browser/mobile; it is better reserved for close-up decorative patches later.
