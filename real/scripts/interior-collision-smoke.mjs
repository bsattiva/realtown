import assert from "node:assert/strict";
import { mkdir, writeFile } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import { build } from "esbuild";

const here = dirname(fileURLToPath(import.meta.url));
const projectRoot = resolve(here, "..");
const compiledPath = resolve(projectRoot, ".tmp", "interiorCollision.mjs");

await mkdir(dirname(compiledPath), { recursive: true });

const bundle = await build({
  entryPoints: [resolve(projectRoot, "src", "interiorCollision.ts")],
  bundle: true,
  format: "esm",
  platform: "node",
  write: false,
});

await writeFile(compiledPath, bundle.outputFiles[0].text, "utf8");

const {
  runInteriorGroundNavigationSmoke,
  resolveInteriorGroundWallCollision,
  scaleInteriorX,
  scaleInteriorZ,
} = await import(pathToFileURL(compiledPath).href + `?v=${Date.now()}`);

const playerRadius = 0.01;
const planPoint = (x, z) => ({ x: scaleInteriorX(x), z: scaleInteriorZ(z) });
const closeTo = (a, b) => Math.abs(a - b) < 0.000001;

function move(previousPlan, targetPlan) {
  const previous = planPoint(previousPlan.x, previousPlan.z);
  const target = planPoint(targetPlan.x, targetPlan.z);
  return {
    target,
    result: resolveInteriorGroundWallCollision(target, previous, playerRadius),
  };
}

{
  const { target, result } = move({ x: -2.0, z: 1.2 }, { x: -2.0, z: 1.82 });
  assert.equal(result.pushed, false, "Kitchen doorway should remain passable.");
  assert.ok(closeTo(result.position.x, target.x), "Kitchen doorway move should not change x.");
  assert.ok(closeTo(result.position.z, target.z), "Kitchen doorway move should not change z.");
}

{
  const { target, result } = move({ x: -2.0, z: 3.75 }, { x: -2.0, z: 4.55 });
  assert.equal(result.pushed, true, "Kitchen back wall penetration should be rejected.");
  assert.ok(result.position.z < target.z, "Kitchen back wall rejection should push the player back inside.");
}

{
  const { target, result } = move({ x: -4.3, z: -3.8 }, { x: -4.3, z: -4.32 });
  assert.equal(result.pushed, false, "Front door opening should remain passable.");
  assert.ok(closeTo(result.position.x, target.x), "Front door move should not change x.");
  assert.ok(closeTo(result.position.z, target.z), "Front door move should not change z.");
}

{
  const { target, result } = move({ x: -5.8, z: -2.6 }, { x: -6.24, z: -2.6 });
  assert.equal(result.pushed, false, "Left exterior wall should be approachable before contact.");
  assert.ok(closeTo(result.position.x, target.x), "Approaching the left exterior wall should not stop early.");
  assert.ok(closeTo(result.position.z, target.z), "Approaching the left exterior wall should not change z.");
}

{
  const { target, result } = move({ x: -0.6, z: -2.6 }, { x: -0.18, z: -2.6 });
  assert.equal(result.pushed, false, "Party/external wall should be approachable before contact.");
  assert.ok(closeTo(result.position.x, target.x), "Approaching the party/external wall should not stop early.");
  assert.ok(closeTo(result.position.z, target.z), "Approaching the party/external wall should not change z.");
}

{
  const { target, result } = move({ x: -4.2, z: 0 }, { x: -5.0, z: 0 });
  assert.equal(result.pushed, true, "Stair/kitchen wall penetration should be rejected.");
  assert.ok(result.position.x > target.x, "Wall rejection should push the player back to the legal side.");
}

{
  const { target, result } = move({ x: -4.55, z: -3.22 }, { x: -5.28, z: -3.22 });
  assert.equal(result.pushed, false, "Lobby-facing kitchen wall should be approachable before contact.");
  assert.ok(closeTo(result.position.x, target.x), "Approaching the lobby-facing kitchen wall should not stop early.");
  assert.ok(closeTo(result.position.z, target.z), "Approaching the lobby-facing kitchen wall should not change z.");
}

{
  const { result } = move({ x: -5.28, z: -3.22 }, { x: -6.1, z: -3.22 });
  assert.equal(result.pushed, true, "Lobby-facing kitchen wall W-press penetration should be rejected.");
  assert.ok(
    result.position.x > scaleInteriorX(-5.31),
    "Lobby-facing kitchen wall rejection should keep the player on the lobby side."
  );
}

{
  const { target, result } = move({ x: -4.55, z: -3.82 }, { x: -5.28, z: -3.82 });
  assert.equal(result.pushed, false, "Front-lobby wall gap should be approachable before contact.");
  assert.ok(closeTo(result.position.x, target.x), "Approaching the front-lobby wall gap should not stop early.");
  assert.ok(closeTo(result.position.z, target.z), "Approaching the front-lobby wall gap should not change z.");
}

{
  const { result } = move({ x: -5.28, z: -3.82 }, { x: -6.1, z: -3.82 });
  assert.equal(result.pushed, true, "Front-lobby wall gap penetration should be rejected.");
  assert.ok(
    result.position.x > scaleInteriorX(-5.31),
    "Front-lobby wall gap rejection should keep the player on the lobby side."
  );
}

{
  const { result } = move({ x: -5.304, z: -2.453 }, { x: -5.449, z: -1.74 });
  assert.equal(result.pushed, true, "Front-lobby wall end should not allow slipping into the stair void.");
  assert.ok(
    result.position.x > scaleInteriorX(-5.31),
    "Front-lobby wall end rejection should keep the player on the lobby side."
  );
}

{
  const { result } = move({ x: -5.304, z: -1.681 }, { x: -4.88, z: -0.77 });
  assert.equal(result.pushed, true, "Under-stairs void should block walking forward from the lobby-side wall.");
  assert.ok(
    result.position.x < scaleInteriorX(-5.29),
    "Under-stairs void rejection should keep the player outside the stair void."
  );
}

{
  const { target, result } = move({ x: -4.2, z: 1.2 }, { x: -4.2, z: 1.82 });
  assert.equal(result.pushed, false, "Stair-side cross-wall opening should remain passable.");
  assert.ok(closeTo(result.position.x, target.x), "Stair-side cross-wall opening move should not change x.");
  assert.ok(closeTo(result.position.z, target.z), "Stair-side cross-wall opening move should not change z.");
}

{
  const result = runInteriorGroundNavigationSmoke(playerRadius);
  assert.equal(result.pass, true, result.failures.join("\n"));
}

console.log("Interior collision smoke tests passed.");
