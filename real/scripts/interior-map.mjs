import { mkdir, writeFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import { build } from "esbuild";

const here = dirname(fileURLToPath(import.meta.url));
const projectRoot = resolve(here, "..");
const compiledPath = resolve(projectRoot, ".tmp", "interiorCollision.mjs");
const outputPath = resolve(projectRoot, "test-artifacts", "interior-map.html");

await mkdir(dirname(compiledPath), { recursive: true });
await mkdir(dirname(outputPath), { recursive: true });

const bundle = await build({
  entryPoints: [resolve(projectRoot, "src", "interiorCollision.ts")],
  bundle: true,
  format: "esm",
  platform: "node",
  write: false,
});

await writeFile(compiledPath, bundle.outputFiles[0].text, "utf8");

const {
  INTERIOR_GROUND_WALL_DEFINITIONS,
  INTERIOR_REACHABLE_POINTS,
} = await import(pathToFileURL(compiledPath).href + `?v=${Date.now()}`);

const planBounds = {
  xMin: -6.65,
  xMax: 0.25,
  zMin: -4.35,
  zMax: 4.35,
};

const width = 1200;
const height = 920;
const margin = 72;
const mapWidth = width - margin * 2;
const mapHeight = height - margin * 2;
const scale = Math.min(mapWidth / (planBounds.xMax - planBounds.xMin), mapHeight / (planBounds.zMax - planBounds.zMin));
const originX = margin + (mapWidth - (planBounds.xMax - planBounds.xMin) * scale) / 2;
const originY = margin + (mapHeight - (planBounds.zMax - planBounds.zMin) * scale) / 2;

function sx(x) {
  return originX + (x - planBounds.xMin) * scale;
}

function sy(z) {
  return originY + (planBounds.zMax - z) * scale;
}

function sw(value) {
  return value * scale;
}

function esc(value) {
  return String(value).replace(/[&<>"']/g, (char) => ({
    "&": "&amp;",
    "<": "&lt;",
    ">": "&gt;",
    '"': "&quot;",
    "'": "&#39;",
  }[char]));
}

function fmt(value) {
  return Number(value).toFixed(2);
}

const rooms = [
  { name: "Front room", xMin: -3.84, xMax: -0.08, zMin: -4.04, zMax: 1.44, fill: "#dceef8" },
  { name: "Kitchen", xMin: -3.84, xMax: -0.08, zMin: 1.56, zMax: 4.04, fill: "#e7f2d0" },
  { name: "Lobby / entry", xMin: -5.31, xMax: -4.19, zMin: -4.04, zMax: -2.45, fill: "#f8e4c5" },
  { name: "Stair / corridor", xMin: -6.34, xMax: -4.77, zMin: -2.45, zMax: 1.44, fill: "#eadcf7" },
  { name: "Rear left room / stair side", xMin: -6.34, xMax: -4.66, zMin: 1.56, zMax: 4.04, fill: "#f5dedb" },
  { name: "Central opening", xMin: -3.84, xMax: -4.19, zMin: -3.02, zMax: -2.33, fill: "#fff3b0" },
  { name: "Cross-wall left opening", xMin: -4.66, xMax: -3.79, zMin: 1.44, zMax: 1.56, fill: "#fff3b0" },
  { name: "Kitchen doorway", xMin: -2.76, xMax: -1.54, zMin: 1.44, zMax: 1.56, fill: "#fff3b0" },
];

const camera = {
  name: "Camera marker: kitchen",
  planX: -2.05,
  planZ: 3.05,
  radius: 0.08,
};

const probes = [
  { name: "Lobby wall repro start", planX: -4.55, planZ: -3.22 },
  { name: "Allowed close-to-wall target", planX: -4.74, planZ: -3.22 },
  { name: "Kitchen center", planX: -2.05, planZ: 3.05 },
];

const gridLines = [];
for (let x = Math.ceil(planBounds.xMin); x <= Math.floor(planBounds.xMax); x += 1) {
  gridLines.push(`<line class="grid" x1="${sx(x)}" y1="${sy(planBounds.zMin)}" x2="${sx(x)}" y2="${sy(planBounds.zMax)}" />`);
  gridLines.push(`<text class="axis x-axis" x="${sx(x)}" y="${sy(planBounds.zMin) + 24}">x ${x}</text>`);
}
for (let z = Math.ceil(planBounds.zMin); z <= Math.floor(planBounds.zMax); z += 1) {
  gridLines.push(`<line class="grid" x1="${sx(planBounds.xMin)}" y1="${sy(z)}" x2="${sx(planBounds.xMax)}" y2="${sy(z)}" />`);
  gridLines.push(`<text class="axis z-axis" x="${sx(planBounds.xMin) - 56}" y="${sy(z) + 4}">z ${z}</text>`);
}

const roomShapes = rooms.map((room) => {
  const x = sx(room.xMin);
  const y = sy(room.zMax);
  const rectWidth = sw(room.xMax - room.xMin);
  const rectHeight = sw(room.zMax - room.zMin);
  return `
    <rect class="room" x="${x}" y="${y}" width="${rectWidth}" height="${rectHeight}" fill="${room.fill}" />
    <text class="room-label" x="${x + rectWidth / 2}" y="${y + rectHeight / 2}">${esc(room.name)}</text>`;
}).join("\n");

const wallShapes = INTERIOR_GROUND_WALL_DEFINITIONS.map((wall, index) => {
  const x = sx(wall.xMin);
  const y = sy(wall.zMax);
  const rectWidth = sw(wall.xMax - wall.xMin);
  const rectHeight = sw(wall.zMax - wall.zMin);
  const labelX = x + Math.max(10, rectWidth / 2);
  const labelY = y + Math.max(12, rectHeight / 2);
  return `
    <rect class="wall" id="wall-${index + 1}" x="${x}" y="${y}" width="${rectWidth}" height="${rectHeight}" />
    <text class="wall-label" x="${labelX}" y="${labelY}">${index + 1}</text>`;
}).join("\n");

const waypointShapes = Object.entries(INTERIOR_REACHABLE_POINTS).map(([name, point]) => `
  <circle class="waypoint" cx="${sx(point.x)}" cy="${sy(point.z)}" r="5" />
  <text class="point-label" x="${sx(point.x) + 8}" y="${sy(point.z) - 8}">${esc(name)}</text>`).join("\n");

const probeShapes = probes.map((probe) => `
  <circle class="probe" cx="${sx(probe.planX)}" cy="${sy(probe.planZ)}" r="7" />
  <text class="point-label probe-label" x="${sx(probe.planX) + 10}" y="${sy(probe.planZ) + 18}">${esc(probe.name)}</text>`).join("\n");

const cameraShape = `
  <circle class="camera-radius" cx="${sx(camera.planX)}" cy="${sy(camera.planZ)}" r="${sw(camera.radius)}" />
  <circle class="camera-dot" cx="${sx(camera.planX)}" cy="${sy(camera.planZ)}" r="5" />
  <text class="camera-label" x="${sx(camera.planX) + 14}" y="${sy(camera.planZ) - 14}">${esc(camera.name)} r=${fmt(camera.radius)}</text>
`;

const wallRows = INTERIOR_GROUND_WALL_DEFINITIONS.map((wall, index) => `
  <tr>
    <td>${index + 1}</td>
    <td>${esc(wall.name)}</td>
    <td>${fmt(wall.xMin)}</td>
    <td>${fmt(wall.xMax)}</td>
    <td>${fmt(wall.zMin)}</td>
    <td>${fmt(wall.zMax)}</td>
  </tr>`).join("\n");

const roomRows = rooms.map((room) => `
  <tr>
    <td>${esc(room.name)}</td>
    <td>${fmt(room.xMin)}</td>
    <td>${fmt(room.xMax)}</td>
    <td>${fmt(room.zMin)}</td>
    <td>${fmt(room.zMax)}</td>
  </tr>`).join("\n");

const waypointRows = Object.entries(INTERIOR_REACHABLE_POINTS).map(([name, point]) => `
  <tr>
    <td>${esc(name)}</td>
    <td>${fmt(point.x)}</td>
    <td>${fmt(point.z)}</td>
  </tr>`).join("\n");

const probeRows = probes.map((probe) => `
  <tr>
    <td>${esc(probe.name)}</td>
    <td>${fmt(probe.planX)}</td>
    <td>${fmt(probe.planZ)}</td>
  </tr>`).join("\n");

const html = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Interior Collision Map</title>
  <style>
    :root {
      color: #17212b;
      background: #f4f1ea;
      font-family: Inter, Segoe UI, Arial, sans-serif;
    }
    body {
      margin: 0;
      padding: 28px;
    }
    h1, h2 {
      margin: 0 0 12px;
    }
    h1 {
      font-size: 26px;
    }
    h2 {
      font-size: 18px;
      margin-top: 28px;
    }
    .shell {
      max-width: 1380px;
      margin: 0 auto;
    }
    .meta {
      margin: 0 0 18px;
      color: #506070;
    }
    .map-wrap {
      overflow: auto;
      background: #fffdf8;
      border: 1px solid #d8d1c2;
      border-radius: 6px;
      padding: 12px;
    }
    svg {
      display: block;
      max-width: 100%;
      height: auto;
      background: #fbfaf5;
    }
    .grid {
      stroke: #d9d4c8;
      stroke-width: 1;
    }
    .axis {
      fill: #6a7280;
      font-size: 13px;
    }
    .room {
      stroke: #9aa3ad;
      stroke-width: 1.5;
      opacity: 0.72;
    }
    .room-label {
      fill: #203040;
      font-size: 16px;
      font-weight: 700;
      text-anchor: middle;
      dominant-baseline: middle;
    }
    .wall {
      fill: #33383f;
      stroke: #111820;
      stroke-width: 1.5;
      opacity: 0.9;
    }
    .wall-label {
      fill: #fff;
      font-size: 13px;
      font-weight: 800;
      text-anchor: middle;
      dominant-baseline: middle;
      pointer-events: none;
    }
    .waypoint {
      fill: #1266d6;
      stroke: white;
      stroke-width: 2;
    }
    .probe {
      fill: #e15b2a;
      stroke: white;
      stroke-width: 2;
    }
    .point-label {
      fill: #123;
      font-size: 12px;
      paint-order: stroke;
      stroke: #fffdf8;
      stroke-width: 4px;
      stroke-linejoin: round;
    }
    .probe-label {
      fill: #8a2f13;
      font-weight: 700;
    }
    .camera-radius {
      fill: rgba(220, 34, 34, 0.16);
      stroke: #d42727;
      stroke-width: 2;
    }
    .camera-dot {
      fill: #d42727;
      stroke: white;
      stroke-width: 2;
    }
    .camera-label {
      fill: #a31c1c;
      font-size: 13px;
      font-weight: 800;
      paint-order: stroke;
      stroke: #fffdf8;
      stroke-width: 4px;
      stroke-linejoin: round;
    }
    .legend {
      display: flex;
      gap: 18px;
      flex-wrap: wrap;
      margin: 12px 0 0;
      color: #334;
      font-size: 14px;
    }
    .key {
      display: inline-flex;
      align-items: center;
      gap: 8px;
    }
    .swatch {
      width: 18px;
      height: 12px;
      border-radius: 2px;
      display: inline-block;
    }
    table {
      width: 100%;
      border-collapse: collapse;
      background: white;
      border: 1px solid #d8d1c2;
      margin: 10px 0 24px;
    }
    th, td {
      padding: 8px 10px;
      border-bottom: 1px solid #e8e1d3;
      text-align: left;
      font-size: 14px;
    }
    th {
      background: #ece6d9;
      font-weight: 800;
    }
    td:first-child {
      font-weight: 700;
    }
    code {
      background: #eee7d8;
      border-radius: 4px;
      padding: 2px 5px;
    }
    .tables {
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      gap: 4px;
    }
  </style>
</head>
<body>
  <main class="shell">
    <h1>Interior Collision Map</h1>
    <p class="meta">Plan coordinates use <code>x</code> left/right and <code>z</code> front/back. Wall numbers on the map match the wall table below.</p>
    <div class="map-wrap">
      <svg viewBox="0 0 ${width} ${height}" role="img" aria-label="Ground floor interior collision map">
        <rect x="${sx(planBounds.xMin)}" y="${sy(planBounds.zMax)}" width="${sw(planBounds.xMax - planBounds.xMin)}" height="${sw(planBounds.zMax - planBounds.zMin)}" fill="#fffdf8" stroke="#786f61" stroke-width="2" />
        ${gridLines.join("\n")}
        ${roomShapes}
        ${wallShapes}
        ${waypointShapes}
        ${probeShapes}
        ${cameraShape}
      </svg>
      <div class="legend">
        <span class="key"><span class="swatch" style="background:#33383f"></span>Named wall rectangle</span>
        <span class="key"><span class="swatch" style="background:#1266d6"></span>Reachability waypoint</span>
        <span class="key"><span class="swatch" style="background:#e15b2a"></span>Test probe point</span>
        <span class="key"><span class="swatch" style="background:#d42727"></span>Camera centre and radius</span>
      </div>
    </div>

    <section class="tables">
      <h2>Walls</h2>
      <table>
        <thead>
          <tr><th>#</th><th>Name</th><th>xMin</th><th>xMax</th><th>zMin</th><th>zMax</th></tr>
        </thead>
        <tbody>${wallRows}</tbody>
      </table>

      <h2>Rooms And Named Areas</h2>
      <table>
        <thead>
          <tr><th>Name</th><th>xMin</th><th>xMax</th><th>zMin</th><th>zMax</th></tr>
        </thead>
        <tbody>${roomRows}</tbody>
      </table>

      <h2>Waypoints</h2>
      <table>
        <thead>
          <tr><th>Name</th><th>x</th><th>z</th></tr>
        </thead>
        <tbody>${waypointRows}</tbody>
      </table>

      <h2>Probe Points</h2>
      <table>
        <thead>
          <tr><th>Name</th><th>x</th><th>z</th></tr>
        </thead>
        <tbody>${probeRows}</tbody>
      </table>

      <h2>Camera Marker</h2>
      <table>
        <thead>
          <tr><th>Name</th><th>x</th><th>z</th><th>radius</th></tr>
        </thead>
        <tbody>
          <tr><td>${esc(camera.name)}</td><td>${fmt(camera.planX)}</td><td>${fmt(camera.planZ)}</td><td>${fmt(camera.radius)}</td></tr>
        </tbody>
      </table>
    </section>
  </main>
</body>
</html>
`;

await writeFile(outputPath, html, "utf8");
console.log(outputPath);
