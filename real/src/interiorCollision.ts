export const INTERIOR_PLAN_SCALE = 1.7;
export const INTERIOR_PLAN_CENTER_X = -3.2;

export type InteriorPlanPoint = {
  x: number;
  z: number;
};

type InteriorPlanWallRect = {
  minX: number;
  maxX: number;
  minZ: number;
  maxZ: number;
};

type InteriorPlanWallDefinition = {
  name: string;
  xMin: number;
  xMax: number;
  zMin: number;
  zMax: number;
};

type InteriorPlanWalkableDefinition = InteriorPlanWallDefinition;

export type InteriorSmokeResult = {
  pass: boolean;
  failures: string[];
};

export type InteriorCollisionResult = {
  position: InteriorPlanPoint;
  pushed: boolean;
  wallName: string | null;
};

export const INTERIOR_GROUND_WALL_DEFINITIONS: InteriorPlanWallDefinition[] = [
  { name: "left exterior wall", xMin: -6.46, xMax: -6.34, zMin: -4.1, zMax: 4.1 },
  { name: "party wall", xMin: -0.08, xMax: 0.08, zMin: -4.1, zMax: 4.1 },
  { name: "front wall left of door", xMin: -6.4, xMax: -5.31, zMin: -4.16, zMax: -4.04 },
  { name: "front wall right of door", xMin: -4.19, xMax: 0, zMin: -4.16, zMax: -4.04 },
  { name: "back wall", xMin: -6.4, xMax: 0, zMin: 4.04, zMax: 4.16 },
  { name: "central wall front segment", xMin: -3.96, xMax: -3.84, zMin: -3.95, zMax: -3.02 },
  { name: "central wall back segment", xMin: -3.96, xMax: -3.84, zMin: -2.33, zMax: 1.5 },
  { name: "kitchen left wall", xMin: -3.96, xMax: -3.84, zMin: 1.5, zMax: 4.1 },
  { name: "front lobby left wall", xMin: -5.43, xMax: -5.31, zMin: -4.04, zMax: 1.5 },
  { name: "under stairs void", xMin: -5.29, xMax: -4.77, zMin: -2.45, zMax: 1.5 },
  { name: "stair corridor wall", xMin: -4.77, xMax: -4.53, zMin: -2.45, zMax: 1.5 },
  { name: "cross wall left segment", xMin: -6.4, xMax: -4.66, zMin: 1.44, zMax: 1.56 },
  { name: "cross wall middle segment", xMin: -3.79, xMax: -2.76, zMin: 1.44, zMax: 1.56 },
  { name: "cross wall right segment", xMin: -1.54, xMax: 0, zMin: 1.44, zMax: 1.56 },
];

export const INTERIOR_GROUND_WALKABLE_DEFINITIONS: InteriorPlanWalkableDefinition[] = [
  { name: "front door threshold", xMin: -4.75, xMax: -4.2, zMin: -4.35, zMax: -4.02 },
  { name: "front lobby", xMin: -5.31, xMax: -4.2, zMin: -4.05, zMax: -2.43 },
  { name: "front lobby wall contact strip", xMin: -5.31, xMax: -5.29, zMin: -2.47, zMax: 1.43 },
  { name: "stair side room", xMin: -6.33, xMax: -5.44, zMin: -3.95, zMax: 1.43 },
  { name: "stair corridor", xMin: -4.52, xMax: -3.97, zMin: -2.6, zMax: 1.45 },
  { name: "central opening", xMin: -4.25, xMax: -3.74, zMin: -3.02, zMax: -2.33 },
  { name: "front room", xMin: -3.77, xMax: -0.1, zMin: -3.95, zMax: 1.45 },
  { name: "stair-side cross opening", xMin: -4.65, xMax: -3.8, zMin: 1.43, zMax: 2.05 },
  { name: "kitchen doorway", xMin: -2.75, xMax: -1.55, zMin: 1.43, zMax: 2.05 },
  { name: "kitchen", xMin: -3.75, xMax: -0.1, zMin: 1.57, zMax: 4.03 },
];

export const INTERIOR_REACHABLE_POINTS = {
  frontDoor: { x: -4.3, z: -3.78 },
  frontDoorInner: { x: -4.3, z: -3.78 },
  entryHall: { x: -4.3, z: -2.55 },
  corridorEntry: { x: -4.25, z: -2.55 },
  centralOpening: { x: -3.9, z: -2.68 },
  frontRoom: { x: -2.1, z: -2.6 },
  corridor: { x: -4.25, z: 1.2 },
  leftCrossOpening: { x: -4.25, z: 1.82 },
  kitchenDoorway: { x: -2.05, z: 1.82 },
  kitchen: { x: -2.05, z: 3.05 },
};

export function scaleInteriorX(x: number) {
  return INTERIOR_PLAN_CENTER_X + (x - INTERIOR_PLAN_CENTER_X) * INTERIOR_PLAN_SCALE;
}

export function scaleInteriorZ(z: number) {
  return z * INTERIOR_PLAN_SCALE;
}

function createInteriorPlanWallRect(planXMin: number, planXMax: number, planZMin: number, planZMax: number): InteriorPlanWallRect {
  const xA = scaleInteriorX(planXMin);
  const xB = scaleInteriorX(planXMax);
  const zA = scaleInteriorZ(planZMin);
  const zB = scaleInteriorZ(planZMax);

  return {
    minX: Math.min(xA, xB),
    maxX: Math.max(xA, xB),
    minZ: Math.min(zA, zB),
    maxZ: Math.max(zA, zB),
  };
}

export function getInteriorGroundWallRects() {
  return INTERIOR_GROUND_WALL_DEFINITIONS.map((wall) =>
    createInteriorPlanWallRect(wall.xMin, wall.xMax, wall.zMin, wall.zMax)
  );
}

function getInteriorGroundWalkableRects() {
  return INTERIOR_GROUND_WALKABLE_DEFINITIONS.map((walkable) =>
    createInteriorPlanWallRect(walkable.xMin, walkable.xMax, walkable.zMin, walkable.zMax)
  );
}

function isPointInsideRect(point: InteriorPlanPoint, rect: InteriorPlanWallRect, radius: number) {
  return (
    point.x >= rect.minX + radius &&
    point.x <= rect.maxX - radius &&
    point.z >= rect.minZ + radius &&
    point.z <= rect.maxZ - radius
  );
}

function isPointInsideWalkableSpace(point: InteriorPlanPoint, radius: number) {
  return getInteriorGroundWalkableRects().some((rect) => isPointInsideRect(point, rect, radius));
}

function clampPointToRect(point: InteriorPlanPoint, rect: InteriorPlanWallRect, radius: number): InteriorPlanPoint {
  return {
    x: Math.min(Math.max(point.x, rect.minX + radius), rect.maxX - radius),
    z: Math.min(Math.max(point.z, rect.minZ + radius), rect.maxZ - radius),
  };
}

function findClosestWalkablePoint(point: InteriorPlanPoint, radius: number) {
  return getInteriorGroundWalkableRects()
    .map((rect) => {
      const candidate = clampPointToRect(point, rect, radius);
      return {
        point: candidate,
        distance: Math.hypot(point.x - candidate.x, point.z - candidate.z),
      };
    })
    .sort((a, b) => a.distance - b.distance)[0]?.point ?? { ...point };
}

function segmentStaysInsideWalkableSpace(previous: InteriorPlanPoint, position: InteriorPlanPoint, radius: number) {
  const distance = Math.hypot(position.x - previous.x, position.z - previous.z);
  const steps = Math.max(1, Math.ceil(distance / 0.08));

  for (let step = 1; step <= steps; step += 1) {
    const t = step / steps;
    const candidate = {
      x: previous.x + (position.x - previous.x) * t,
      z: previous.z + (position.z - previous.z) * t,
    };

    if (!isPointInsideWalkableSpace(candidate, radius)) {
      return false;
    }
  }

  return true;
}

function resolveToWalkableSpace(position: InteriorPlanPoint, previous: InteriorPlanPoint, radius: number): InteriorCollisionResult {
  if (isPointInsideWalkableSpace(position, radius) && segmentStaysInsideWalkableSpace(previous, position, radius)) {
    return {
      position: { x: position.x, z: position.z },
      pushed: false,
      wallName: null,
    };
  }

  if (!isPointInsideWalkableSpace(previous, radius)) {
    return {
      position: findClosestWalkablePoint(position, radius),
      pushed: true,
      wallName: "outside walkable interior",
    };
  }

  let resolved = { x: previous.x, z: previous.z };
  const distance = Math.hypot(position.x - previous.x, position.z - previous.z);
  const steps = Math.max(1, Math.ceil(distance / 0.08));
  let low = 0;
  let high = 1;

  for (let step = 1; step <= steps; step += 1) {
    const t = step / steps;
    const candidate = {
      x: previous.x + (position.x - previous.x) * t,
      z: previous.z + (position.z - previous.z) * t,
    };

    if (!isPointInsideWalkableSpace(candidate, radius)) {
      high = t;
      break;
    }

    low = t;
    resolved = candidate;
  }

  for (let i = 0; i < 18; i += 1) {
    const mid = (low + high) / 2;
    const candidate = {
      x: previous.x + (position.x - previous.x) * mid,
      z: previous.z + (position.z - previous.z) * mid,
    };

    if (isPointInsideWalkableSpace(candidate, radius)) {
      resolved = candidate;
      low = mid;
    } else {
      high = mid;
    }
  }

  return {
    position: resolved,
    pushed: true,
    wallName: "outside walkable interior",
  };
}

function pushPointOutOfWall(
  position: InteriorPlanPoint,
  previous: InteriorPlanPoint,
  rect: InteriorPlanWallRect,
  radius: number
) {
  const wallWidth = rect.maxX - rect.minX;
  const wallDepth = rect.maxZ - rect.minZ;
  const expandX = wallWidth <= wallDepth;
  const expandZ = wallDepth < wallWidth;
  const minX = rect.minX - (expandX ? radius : 0);
  const maxX = rect.maxX + (expandX ? radius : 0);
  const minZ = rect.minZ - (expandZ ? radius : 0);
  const maxZ = rect.maxZ + (expandZ ? radius : 0);

  if (position.x <= minX || position.x >= maxX || position.z <= minZ || position.z >= maxZ) {
    if (!segmentIntersectsRect(previous, position, minX, maxX, minZ, maxZ)) {
      return false;
    }
  }

  if (previous.x <= minX) {
    position.x = minX;
  } else if (previous.x >= maxX) {
    position.x = maxX;
  } else if (previous.z <= minZ) {
    position.z = minZ;
  } else if (previous.z >= maxZ) {
    position.z = maxZ;
  } else {
    const distances = [
      { axis: "x" as const, value: minX, distance: Math.abs(position.x - minX) },
      { axis: "x" as const, value: maxX, distance: Math.abs(maxX - position.x) },
      { axis: "z" as const, value: minZ, distance: Math.abs(position.z - minZ) },
      { axis: "z" as const, value: maxZ, distance: Math.abs(maxZ - position.z) },
    ].sort((a, b) => a.distance - b.distance);
    const nearest = distances[0];

    if (nearest.axis === "x") {
      position.x = nearest.value;
    } else {
      position.z = nearest.value;
    }
  }

  return true;
}

function segmentIntersectsRect(
  previous: InteriorPlanPoint,
  position: InteriorPlanPoint,
  minX: number,
  maxX: number,
  minZ: number,
  maxZ: number
) {
  const dx = position.x - previous.x;
  const dz = position.z - previous.z;
  let tMin = 0;
  let tMax = 1;

  if (dx === 0) {
    if (previous.x <= minX || previous.x >= maxX) {
      return false;
    }
  } else {
    const tx1 = (minX - previous.x) / dx;
    const tx2 = (maxX - previous.x) / dx;
    tMin = Math.max(tMin, Math.min(tx1, tx2));
    tMax = Math.min(tMax, Math.max(tx1, tx2));
  }

  if (dz === 0) {
    if (previous.z <= minZ || previous.z >= maxZ) {
      return false;
    }
  } else {
    const tz1 = (minZ - previous.z) / dz;
    const tz2 = (maxZ - previous.z) / dz;
    tMin = Math.max(tMin, Math.min(tz1, tz2));
    tMax = Math.min(tMax, Math.max(tz1, tz2));
  }

  return tMax >= tMin && tMax >= 0 && tMin <= 1;
}

export function resolveInteriorGroundWallCollision(
  position: InteriorPlanPoint,
  previous: InteriorPlanPoint,
  radius: number
): InteriorCollisionResult {
  return resolveToWalkableSpace(position, previous, radius);
}

function toWorldPoint(point: InteriorPlanPoint): InteriorPlanPoint {
  return {
    x: scaleInteriorX(point.x),
    z: scaleInteriorZ(point.z),
  };
}

function distance2d(a: InteriorPlanPoint, b: InteriorPlanPoint) {
  return Math.hypot(a.x - b.x, a.z - b.z);
}

function isCloseToPoint(a: InteriorPlanPoint, b: InteriorPlanPoint, tolerance: number) {
  return Math.abs(a.x - b.x) <= tolerance && Math.abs(a.z - b.z) <= tolerance;
}

function moveInSteps(from: InteriorPlanPoint, to: InteriorPlanPoint, radius: number) {
  let previous = { ...from };
  let current = { ...from };
  let pushed = false;
  const distance = distance2d(from, to);
  const steps = Math.max(1, Math.ceil(distance / 0.12));

  for (let step = 1; step <= steps; step += 1) {
    const t = step / steps;
    const target = {
      x: from.x + (to.x - from.x) * t,
      z: from.z + (to.z - from.z) * t,
    };
    const resolved = resolveInteriorGroundWallCollision(target, previous, radius);
    current = resolved.position;
    pushed = pushed || resolved.pushed;
    previous = current;
  }

  return { position: current, pushed };
}

function assertReachableRoute(
  failures: string[],
  name: string,
  waypointKeys: Array<keyof typeof INTERIOR_REACHABLE_POINTS>,
  radius: number
) {
  let current = toWorldPoint(INTERIOR_REACHABLE_POINTS[waypointKeys[0]]);

  for (const waypointKey of waypointKeys.slice(1)) {
    const target = toWorldPoint(INTERIOR_REACHABLE_POINTS[waypointKey]);
    const result = moveInSteps(current, target, radius);

    if (result.pushed || !isCloseToPoint(result.position, target, 0.015)) {
      failures.push(
        `${name} should reach ${String(waypointKey)} without wall collision; stopped at x=${result.position.x.toFixed(
          3
        )}, z=${result.position.z.toFixed(3)}.`
      );
      return;
    }

    current = result.position;
  }
}

function assertBlockedWallProbe(
  failures: string[],
  wall: InteriorPlanWallDefinition,
  fromPlan: InteriorPlanPoint,
  toPlan: InteriorPlanPoint,
  crossed: (point: InteriorPlanPoint) => boolean,
  radius: number
) {
  const from = toWorldPoint(fromPlan);
  const to = toWorldPoint(toPlan);
  const result = moveInSteps(from, to, radius);

  if (!result.pushed || crossed(result.position)) {
    failures.push(
      `${wall.name} should block movement from x=${fromPlan.x.toFixed(2)}, z=${fromPlan.z.toFixed(
        2
      )} to x=${toPlan.x.toFixed(2)}, z=${toPlan.z.toFixed(2)}.`
    );
  }
}

function assertSolidWallBlocks(failures: string[], wall: InteriorPlanWallDefinition, radius: number) {
  const width = wall.xMax - wall.xMin;
  const depth = wall.zMax - wall.zMin;
  const samples = [0.3, 0.5, 0.7];
  const probeDistance = 0.75;

  if (width <= depth) {
    const centerX = (wall.xMin + wall.xMax) / 2;

    samples.forEach((sample) => {
      const z = wall.zMin + depth * sample;
      assertBlockedWallProbe(
        failures,
        wall,
        { x: centerX - probeDistance, z },
        { x: centerX + probeDistance, z },
        (point) => point.x > scaleInteriorX(centerX),
        radius
      );
      assertBlockedWallProbe(
        failures,
        wall,
        { x: centerX + probeDistance, z },
        { x: centerX - probeDistance, z },
        (point) => point.x < scaleInteriorX(centerX),
        radius
      );
    });
    return;
  }

  const centerZ = (wall.zMin + wall.zMax) / 2;

  samples.forEach((sample) => {
    const x = wall.xMin + width * sample;
    assertBlockedWallProbe(
      failures,
      wall,
      { x, z: centerZ - probeDistance },
      { x, z: centerZ + probeDistance },
      (point) => point.z > scaleInteriorZ(centerZ),
      radius
    );
    assertBlockedWallProbe(
      failures,
      wall,
      { x, z: centerZ + probeDistance },
      { x, z: centerZ - probeDistance },
      (point) => point.z < scaleInteriorZ(centerZ),
      radius
    );
  });
}

function assertWalkableBoundaryBlocks(failures: string[], radius: number) {
  const minX = -6.35;
  const maxX = -0.1;
  const minZ = -4.35;
  const maxZ = 4.05;
  const step = 0.25;
  const directions = [
    { x: step, z: 0 },
    { x: -step, z: 0 },
    { x: 0, z: step },
    { x: 0, z: -step },
  ];

  for (let x = minX; x <= maxX; x += step) {
    for (let z = minZ; z <= maxZ; z += step) {
      const fromPlan = { x, z };
      const from = toWorldPoint(fromPlan);
      if (!isPointInsideWalkableSpace(from, radius)) {
        continue;
      }

      directions.forEach((direction) => {
        const toPlan = { x: x + direction.x, z: z + direction.z };
        const to = toWorldPoint(toPlan);
        if (isPointInsideWalkableSpace(to, radius)) {
          return;
        }

        const result = moveInSteps(from, to, radius);
        if (!result.pushed || !isPointInsideWalkableSpace(result.position, radius)) {
          failures.push(
            `walkable boundary should block from x=${fromPlan.x.toFixed(2)}, z=${fromPlan.z.toFixed(
              2
            )} to x=${toPlan.x.toFixed(2)}, z=${toPlan.z.toFixed(2)}.`
          );
        }
      });
    }
  }
}

export function runInteriorGroundNavigationSmoke(radius = 0.38): InteriorSmokeResult {
  const failures: string[] = [];

  assertReachableRoute(
    failures,
    "front door to corridor",
    ["frontDoor", "frontDoorInner", "entryHall", "corridorEntry", "corridor"],
    radius
  );
  assertReachableRoute(
    failures,
    "corridor to stair-side cross-wall opening",
    ["corridor", "leftCrossOpening"],
    radius
  );
  assertReachableRoute(
    failures,
    "front door to front room",
    ["frontDoor", "frontDoorInner", "entryHall", "centralOpening", "frontRoom"],
    radius
  );
  assertReachableRoute(
    failures,
    "front room to kitchen",
    ["frontRoom", "kitchenDoorway", "kitchen"],
    radius
  );
  assertReachableRoute(
    failures,
    "corridor to kitchen through front room",
    ["corridor", "corridorEntry", "entryHall", "centralOpening", "frontRoom", "kitchenDoorway", "kitchen"],
    radius
  );

  assertWalkableBoundaryBlocks(failures, radius);

  return {
    pass: failures.length === 0,
    failures,
  };
}
