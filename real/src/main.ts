import {
  AbstractMesh,
  Color3,
  DynamicTexture,
  Engine,
  HemisphericLight,
  VertexData,
  Mesh,
  MeshBuilder,
  PointLight,
  PointerEventTypes,
  Scene,
  SceneLoader,
  StandardMaterial,
  Texture,
  UniversalCamera,
  Vector3,
} from "@babylonjs/core";
import "@babylonjs/loaders/glTF";
import {
  INTERIOR_PLAN_CENTER_X,
  INTERIOR_PLAN_SCALE,
  INTERIOR_GROUND_WALL_DEFINITIONS,
  type InteriorPlanPoint,
  resolveInteriorGroundWallCollision,
  runInteriorGroundNavigationSmoke,
  scaleInteriorX,
  scaleInteriorZ,
} from "./interiorCollision";
import "./style.css";

if (window.location.hostname === "127.0.0.1") {
  const canonicalUrl = new URL(window.location.href);
  canonicalUrl.hostname = "localhost";
  window.location.replace(canonicalUrl.toString());
}

const canvas = document.querySelector<HTMLCanvasElement>("#renderCanvas");
const unityInteriorHost = document.querySelector<HTMLDivElement>("#unityInteriorHost");
const unityInteriorFrame = document.querySelector<HTMLIFrameElement>("#unityInteriorFrame");
const unityInteriorFallback = document.querySelector<HTMLDivElement>("#unityInteriorFallback");
const unityInteriorStatus = document.querySelector<HTMLSpanElement>("#unityInteriorStatus");
const unityInteriorExit = document.querySelector<HTMLButtonElement>("#unityInteriorExit");

if (!canvas) {
  throw new Error("Canvas element not found.");
}

const renderCanvas = canvas;

const CHUNK_SIZE = 120;
const ACTIVE_CHUNK_RADIUS = 0;
const PREVIEW_CHUNK_RADIUS = 1;
const JUNCTION_DETAIL_DISTANCE = 24;
const HOUSE_SPACING = 26;
const HOUSE_SCALE = 1.35;
const BUILDINGS_PER_ROW = 4;
const BUILDING_ROWS = 2;
const BUILDING_COUNT = BUILDINGS_PER_ROW * BUILDING_ROWS;
const HOUSE_COUNT = BUILDING_COUNT * 2;
const ROW_Z_OFFSET = 18;
const SEMI_FULL_MODEL_LOAD_DISTANCE = 28;
const SEMI_FULL_MODEL_UNLOAD_DISTANCE = 42;
const COTTAGE_CROSS_CHUNK = 2;
const COTTAGE_CROSS_LOCAL_X = -CHUNK_SIZE / 2;
const COTTAGE_ROW_X_OFFSET = 18;
const COTTAGE_SPACING = 24;
const COTTAGE_SCALE = 1.15;
const COTTAGE_FULL_SCALE = COTTAGE_SCALE * 1.015;
const COTTAGES_PER_ROW = 4;
const COTTAGE_TILE_CENTER_OFFSET = 100;
const COTTAGE_TILE_EXTRA_COUNT = 3;
const COTTAGE_TILE_STEP = COTTAGES_PER_ROW * COTTAGE_SPACING;
const COTTAGE_DETAIL_DISTANCE = 92;
const COTTAGE_FULL_MODEL_PRELOAD_DISTANCE = 22;
const COTTAGE_FULL_MODEL_REVEAL_DISTANCE = 4.8;
const COTTAGE_FULL_MODEL_UNLOAD_DISTANCE = 28;
const ROAD_WIDTH = 10;
const STREET_LENGTH = CHUNK_SIZE * 0.92;
const SIDEWALK_WIDTH = 4;
const CURB_WIDTH = 0.35;
const CURB_HEIGHT = 0.18;
const LAMP_POST_HEIGHT = 4.2;
const DOOR_PATH_WIDTH = 1.35;
const DOOR_OFFSET_X = 3 * HOUSE_SCALE;
const FRONT_HEDGE_DOOR_GAP = DOOR_PATH_WIDTH * 2.2;
const COTTAGE_FRONT_HEDGE_DOOR_GAP = DOOR_PATH_WIDTH * 2.2;
const FRONT_HEDGE_HEIGHT = 2.0;
const DIVIDER_HEDGE_HEIGHT = 2.0;
const HEDGE_DEPTH = 0.55;
const BACKYARD_DEPTH = 24;
const BACKYARD_START_OFFSET = 4.4;
const HOUSES_PER_SIDE = BUILDINGS_PER_ROW * 2;
const INTERIOR_MODEL = "semidetached_left_interior.glb?v=wide-180";
const UNITY_INTERIOR_URL = "/unity-interior/index.html";
const ADDRESS_STREET_NAME = "Hedge st";
const KEYBOARD_TURN_SPEED = 0.035;
const REALBACK_URL = import.meta.env.VITE_REALBACK_URL ?? "/real_tiles";
const BRICKBACK_BASE_URL = "http://localhost:8082";
const BRICKBACK_ORIGIN = new URL(BRICKBACK_BASE_URL).origin;
const DEBUG_COTTAGE_MESHES = new URLSearchParams(window.location.search).has("debugCottage");
const CONSTRUCTION_MESSAGE = "Under construction!";
const DEVELOPMENT_PROMPT_DISTANCE = 7.5;
const HEDGE_ST_CONSTRUCTION_SPAN = CHUNK_SIZE;
const COTTAGE_ST_CONSTRUCTION_SPAN = 86;
const SIDE_STREET_CONSTRUCTION_SPAN = 32;
const WORLD_UPDATE_INTERVAL_MS = 180;
const ENABLE_LAMP_POINT_LIGHTS = false;
const WALK_BASE_SPEED = 0.24;
const WALK_STEP_FREQUENCY = 15.5;
const WALK_HEAD_BOB_HEIGHT = 0.012;
const WALK_HEAD_BOB_SMOOTHING = 0.18;
const AUTH_STORAGE_KEY = "brickback-authenticated";
const BALANCE_STORAGE_KEY = "brickback-balance-units";
const WELCOME_PACKAGE_STORAGE_PREFIX = "brickback-welcome-package-seen:";
const RESIDENCY_WELCOME_STORAGE_PREFIX = "brickback-residency-welcome-seen:";

type FinanceSummary = {
  bankId: string;
  accountId: string;
  ownerUuid: string;
  balanceUnits: number;
  residentialWelcomePackageGranted: boolean;
  residentialWelcomePackageUnits: number;
};

type BrickbackRegistrationCompleteMessage = {
  type: "brickback-registration-complete";
  returnTo?: string;
  welcomePackageUnits?: number;
};

type BrickbackLoginCompleteMessage = {
  type: "brickback-login-complete";
  returnTo?: string;
  firstVerifiedLogin?: boolean;
  ownerUuid?: string;
  balanceUnits?: number;
  residentialWelcomePackageGranted?: boolean;
  residentialWelcomePackageUnits?: number;
  showResidencyWelcome?: boolean;
};

type BrickbackLoginBlockedMessage = {
  type: "brickback-login-blocked";
  reason?: "email-not-verified";
};

type BrickbackFinanceBalanceUpdatedMessage = {
  type: "brickback-finance-balance-updated";
  balanceUnits?: number;
  ownerUuid?: string;
};

type BrickbackFinanceSummaryEvent = CustomEvent<{
  summary: FinanceSummary;
  residencyWelcomeShown: boolean;
}>;

type BrickbackShowResidencyWelcomeEvent = CustomEvent<{
  summary: FinanceSummary;
}>;

declare global {
  interface Window {
    __realTest?: {
      enterInterior: () => Promise<ReturnType<typeof getRealTestState>>;
      enterUnityInterior: () => Promise<ReturnType<typeof getRealTestState>>;
      exitUnityInterior: () => Promise<ReturnType<typeof getRealTestState>>;
      getState: () => ReturnType<typeof getRealTestState>;
      runInteriorNavigationSmoke: () => ReturnType<typeof runInteriorGroundNavigationSmoke>;
      runInteriorRuntimeWallSmoke: () => Promise<RuntimeInteriorSmokeResult>;
      runInteriorKeyboardWalkTrace: () => Promise<Awaited<ReturnType<typeof runInteriorKeyboardWalkTrace>>>;
      runStreetToKitchenWallControlTrace: () => Promise<Awaited<ReturnType<typeof runStreetToKitchenWallControlTrace>>>;
    };
  }
}

const engine = new Engine(renderCanvas, true, {
  preserveDrawingBuffer: true,
  stencil: true,
});

const scene = new Scene(engine);
scene.clearColor.set(0.58, 0.68, 0.78, 1);
scene.collisionsEnabled = true;
scene.gravity = new Vector3(0, -0.35, 0);
scene.fogMode = Scene.FOGMODE_LINEAR;
scene.fogColor = new Color3(0.58, 0.68, 0.78);
scene.fogStart = 30;
scene.fogEnd = 120;

const camera = new UniversalCamera("Player Camera", new Vector3(0, 2.2, -4), scene);
camera.attachControl(renderCanvas, true);
camera.setTarget(new Vector3(18, 2.6, -4));
camera.applyGravity = false;
camera.checkCollisions = true;
const STREET_PLAYER_ELLIPSOID = new Vector3(0.42, 0.85, 0.42);
const INTERIOR_PLAYER_ELLIPSOID = new Vector3(0.01, 0.85, 0.01);
camera.ellipsoid = STREET_PLAYER_ELLIPSOID.clone();
camera.minZ = 0.05;
camera.speed = WALK_BASE_SPEED;
camera.angularSensibility = 2200;
camera.keysUp = [38, 87];
camera.keysDown = [40, 83, 88];
camera.keysLeft = [37, 65];
camera.keysRight = [39, 68];

const light = new HemisphericLight("Sky Light", new Vector3(0.4, 1, 0.25), scene);
light.intensity = 0.92;
light.groundColor = new Color3(0.38, 0.36, 0.30);

const grassMaterial = new StandardMaterial("Grass Material", scene);
const grassTexture = new Texture("/models/grass_tile.png", scene);
grassTexture.uScale = 24;
grassTexture.vScale = 24;
grassMaterial.diffuseTexture = grassTexture;
grassMaterial.specularColor = Color3.Black();

const roadMaterial = new StandardMaterial("Road Material", scene);
roadMaterial.diffuseColor = new Color3(0.18, 0.18, 0.17);
roadMaterial.specularColor = Color3.Black();

const sidewalkMaterial = new StandardMaterial("Sidewalk Material", scene);
sidewalkMaterial.diffuseColor = new Color3(0.58, 0.58, 0.54);
sidewalkMaterial.specularColor = Color3.Black();

const pathMaterial = new StandardMaterial("Door Path Material", scene);
pathMaterial.diffuseColor = new Color3(0.5, 0.5, 0.46);
pathMaterial.specularColor = Color3.Black();
pathMaterial.diffuseTexture = createPavingTexture("Door Path Texture", 8);

const curbMaterial = new StandardMaterial("Curb Material", scene);
curbMaterial.diffuseColor = new Color3(0.68, 0.68, 0.64);
curbMaterial.specularColor = Color3.Black();
curbMaterial.diffuseTexture = createPavingTexture("Curb Concrete Texture", 12);

const lampIronMaterial = new StandardMaterial("Wrought Iron Material", scene);
lampIronMaterial.diffuseColor = new Color3(0.015, 0.014, 0.013);
lampIronMaterial.specularColor = new Color3(0.28, 0.26, 0.22);

const lampGlassMaterial = new StandardMaterial("Warm Lamp Glass Material", scene);
lampGlassMaterial.diffuseColor = new Color3(1, 0.78, 0.36);
lampGlassMaterial.emissiveColor = new Color3(0.9, 0.48, 0.12);
lampGlassMaterial.alpha = 0.72;

const hedgeMaterial = new StandardMaterial("Hedge Material", scene);
hedgeMaterial.diffuseColor = new Color3(0.34, 0.58, 0.22);
hedgeMaterial.emissiveColor = new Color3(0.03, 0.08, 0.02);
hedgeMaterial.specularColor = Color3.Black();
hedgeMaterial.diffuseTexture = createHedgeTexture();

const previewBuildingMaterial = new StandardMaterial("Preview Building Material", scene);
previewBuildingMaterial.diffuseColor = new Color3(0.42, 0.30, 0.24);
previewBuildingMaterial.alpha = 0.72;
previewBuildingMaterial.specularColor = Color3.Black();

const previewRoofMaterial = new StandardMaterial("Preview Roof Material", scene);
previewRoofMaterial.diffuseColor = new Color3(0.12, 0.12, 0.11);
previewRoofMaterial.alpha = 0.76;
previewRoofMaterial.specularColor = Color3.Black();

const previewWindowMaterial = new StandardMaterial("Preview Window Material", scene);
previewWindowMaterial.diffuseColor = new Color3(0.76, 0.82, 0.84);
previewWindowMaterial.alpha = 0.64;
previewWindowMaterial.specularColor = Color3.Black();

const semiWindowMaterial = new StandardMaterial("Medium Semidetached Window Material", scene);
semiWindowMaterial.diffuseColor = new Color3(0.46, 0.50, 0.50);
semiWindowMaterial.specularColor = new Color3(0.08, 0.08, 0.08);

const previewDoorMaterial = new StandardMaterial("Preview Door Material", scene);
previewDoorMaterial.diffuseColor = new Color3(0.22, 0.04, 0.03);
previewDoorMaterial.alpha = 0.7;
previewDoorMaterial.specularColor = Color3.Black();

const semiWallMaterial = new StandardMaterial("Medium Semidetached Wall Material", scene);
semiWallMaterial.diffuseColor = new Color3(0.67, 0.34, 0.24);
semiWallMaterial.specularColor = Color3.Black();
semiWallMaterial.diffuseTexture = null;

const semiMortarOverlayMaterial = new StandardMaterial("Medium Semidetached Mortar Overlay Material", scene);
const semiMortarOverlayTexture = createMediumMortarOverlayTexture();
semiMortarOverlayMaterial.diffuseColor = Color3.White();
semiMortarOverlayMaterial.diffuseTexture = semiMortarOverlayTexture;
semiMortarOverlayMaterial.opacityTexture = semiMortarOverlayTexture;
semiMortarOverlayMaterial.useAlphaFromDiffuseTexture = true;
semiMortarOverlayMaterial.backFaceCulling = false;
semiMortarOverlayMaterial.specularColor = Color3.Black();

const semiRoofMaterial = new StandardMaterial("Medium Semidetached Roof Material", scene);
semiRoofMaterial.diffuseColor = new Color3(0.12, 0.13, 0.13);
semiRoofMaterial.specularColor = Color3.Black();

const semiDoorMaterial = new StandardMaterial("Medium Semidetached Door Material", scene);
semiDoorMaterial.diffuseColor = new Color3(0.45, 0.02, 0.018);
semiDoorMaterial.specularColor = Color3.Black();

const cottageWallMaterial = new StandardMaterial("Light Cottage Wall Material", scene);
cottageWallMaterial.diffuseColor = new Color3(0.82, 0.80, 0.66);
cottageWallMaterial.specularColor = Color3.Black();

const cottageRoofMaterial = new StandardMaterial("Cottage Roof Material", scene);
cottageRoofMaterial.diffuseColor = new Color3(0.48, 0.18, 0.09);
cottageRoofMaterial.specularColor = Color3.Black();

const cottageDoorMaterial = new StandardMaterial("Cottage Dark Blue Door Material", scene);
cottageDoorMaterial.diffuseColor = new Color3(0.02, 0.07, 0.18);
cottageDoorMaterial.specularColor = Color3.Black();

const cottageTrimMaterial = new StandardMaterial("Cottage White Trim Material", scene);
cottageTrimMaterial.diffuseColor = new Color3(0.88, 0.86, 0.78);
cottageTrimMaterial.specularColor = Color3.Black();
cottageTrimMaterial.backFaceCulling = false;

const previewCottageWallMaterial = new StandardMaterial("Preview Cottage Wall Material", scene);
previewCottageWallMaterial.diffuseColor = new Color3(0.82, 0.80, 0.66);
previewCottageWallMaterial.alpha = 0.72;
previewCottageWallMaterial.specularColor = Color3.Black();

const previewCottageRoofMaterial = new StandardMaterial("Preview Cottage Roof Material", scene);
previewCottageRoofMaterial.diffuseColor = new Color3(0.48, 0.18, 0.09);
previewCottageRoofMaterial.alpha = 0.76;
previewCottageRoofMaterial.specularColor = Color3.Black();

const previewCottageWindowMaterial = new StandardMaterial("Preview Cottage Window Material", scene);
previewCottageWindowMaterial.diffuseColor = new Color3(0.62, 0.66, 0.65);
previewCottageWindowMaterial.alpha = 0.82;
previewCottageWindowMaterial.specularColor = Color3.Black();

const mediumCottageWindowMaterial = new StandardMaterial("Medium Cottage Window Material", scene);
mediumCottageWindowMaterial.diffuseColor = new Color3(0.43, 0.49, 0.5);
mediumCottageWindowMaterial.emissiveColor = new Color3(0.015, 0.018, 0.018);
mediumCottageWindowMaterial.specularColor = Color3.Black();
mediumCottageWindowMaterial.backFaceCulling = false;

const addressPlateBackingMaterial = new StandardMaterial("Address Plate Backing Material", scene);
addressPlateBackingMaterial.diffuseColor = new Color3(0.08, 0.07, 0.055);
addressPlateBackingMaterial.specularColor = new Color3(0.2, 0.18, 0.12);

const constructionBrickMaterial = new StandardMaterial("Construction Brick Material", scene);
constructionBrickMaterial.diffuseColor = new Color3(0.58, 0.22, 0.13);
constructionBrickMaterial.specularColor = Color3.Black();
constructionBrickMaterial.diffuseTexture = createConstructionBrickTexture();

const constructionPostMaterial = new StandardMaterial("Construction Fence Post Material", scene);
constructionPostMaterial.diffuseColor = new Color3(0.09, 0.075, 0.055);
constructionPostMaterial.specularColor = Color3.Black();

const loadedChunks = new Map<number, Mesh>();
const previewChunks = new Map<number, Mesh>();
const loadingChunks = new Set<number>();
const cottageTileContents = new Map<number, { root: Mesh; detailed: boolean }>();
const cottageInstances = new Map<string, CottageInstance>();
const semidetachedInstances = new Map<string, SemidetachedInstance>();
const availableTiles = new Set<string>();
const surveyedTiles = new Set<string>();
const constructionBarriers = new Map<string, Mesh>();
const staticWorldColliders: Mesh[] = [];
const semidetachedHouseNumbersByChunk = new Map<number, { north: number[]; south: number[] }>();
const cottageHouseNumbersByTile = new Map<number, { west: number[]; east: number[] }>();
let currentChunkIndex = 0;
let houseMeshCount = 0;
let houseTemplateRoot: Mesh | null = null;
let mediumHouseTemplateRoot: Mesh | null = null;
let cottageTemplateRoot: Mesh | null = null;
let lastTileFetchKey = "";
let lastConstructionSignature = "";
let realbackReady = false;
let lastWorldUpdate = 0;
let constructionSignMaterial: StandardMaterial | null = null;
let worldMode: "street" | "semidetachedInterior" | "unityInterior" = "street";
let interiorRoot: Mesh | null = null;
let interiorLoading = false;
let savedStreetCamera: { position: Vector3; rotation: Vector3 } | null = null;
let suppressDoorActionsUntil = 0;
const INTERIOR_SPAWN_POSITION = new Vector3(scaleInteriorX(-4.15), 1.12, scaleInteriorZ(3.45));
const INTERIOR_ESCAPE_BOUNDS = {
  minX: scaleInteriorX(-7.1),
  maxX: scaleInteriorX(0.7),
  minY: 0.25,
  maxY: 6.2,
  minZ: scaleInteriorZ(-4.8),
  maxZ: scaleInteriorZ(4.8),
};
const INTERIOR_PLAY_BOUNDS = {
  minX: scaleInteriorX(-6.24),
  maxX: scaleInteriorX(-0.18),
  minZ: scaleInteriorZ(-4.35),
  maxZ: scaleInteriorZ(4.35),
};
const INTERIOR_EYE_HEIGHT = 1.12;
const INTERIOR_UPPER_FLOOR_Y = 2.62;
const INTERIOR_UPPER_EYE_HEIGHT = INTERIOR_EYE_HEIGHT + INTERIOR_UPPER_FLOOR_Y;
const INTERIOR_LOOK_TARGET = new Vector3(scaleInteriorX(-3.2), INTERIOR_EYE_HEIGHT, scaleInteriorZ(0.4));
const INTERIOR_STAIR = {
  minX: scaleInteriorX(-5.9),
  maxX: scaleInteriorX(-5.2),
  bottomZ: scaleInteriorZ(-2.35),
  topZ: scaleInteriorZ(0.95),
};
const INTERIOR_GROUND_WALL_GUARD_RADIUS = 0.01;
const INTERIOR_CAMERA_POSES = [
  { x: -4.15, z: 3.45, targetX: -3.2, targetZ: 0.4 },
  { x: -2.05, z: 3.15, targetX: -2.8, targetZ: 1.5 },
  { x: -2.05, z: 2.15, targetX: -3.6, targetZ: 1.5 },
  { x: -2.15, z: -2.65, targetX: -3.8, targetZ: -2.6 },
  { x: -4.85, z: -3.35, targetX: -4.4, targetZ: -2.2 },
];
let interiorFloorLevel: "ground" | "upper" = "ground";
let interiorStairAssistActive = false;
let lastInteriorCameraPosition: Vector3 | null = null;
let lastInteriorSafeGroundPosition: Vector3 | null = null;
type DebugNumber = number | null;
type DebugWorldPoint = { x: DebugNumber; y: DebugNumber; z: DebugNumber };
type DebugPlanPoint = { x: DebugNumber; z: DebugNumber };
let lastInteriorWallGuardEvent: {
  kind: "resolved-wall";
  floor: "ground" | "upper";
  wallName?: string | null;
  previous: DebugWorldPoint;
  attempted: DebugWorldPoint;
  resolved: DebugWorldPoint;
  previousPlan: DebugPlanPoint;
  attemptedPlan: DebugPlanPoint;
  resolvedPlan: DebugPlanPoint;
} | null = null;
let lastInteriorBoundsEvent: {
  attemptedPlan: DebugPlanPoint;
  resolvedPlan: DebugPlanPoint;
} | null = null;

type RealTileDto = {
  id: number;
  uuid?: string;
  coord: { x: number; z: number };
  layoutUuid?: string;
};

type RealBuildingDto = {
  id?: number;
  uuid?: string;
  tileId: number;
  tileUuid?: string;
  modelKey: string;
  houseNumber: number | null;
  positionX: number | string;
  positionZ: number | string;
};

type RealTilesResponse = {
  tiles: RealTileDto[];
  buildings: RealBuildingDto[];
};

type CottageInstance = {
  key: string;
  tileCenterZ: number;
  localX: number;
  localZ: number;
  cottageIndex: number;
  rowName: string;
  parent: Mesh;
  worldPosition: Vector3;
  rotation: number;
  houseNumber: number | null;
  proceduralRoot: Mesh | null;
  fullRoot: Mesh | null;
  fullVisible: boolean;
  loading: boolean;
};

type SemidetachedInstance = {
  key: string;
  worldPosition: Vector3;
  rotation: number;
  addresses: number[];
  proceduralRoot: Mesh;
  fullRoot: Mesh | null;
  loading: boolean;
};

type DoorMetadata = {
  action: "enterSemidetached" | "exitSemidetached";
  address?: string;
};

function semidetachedDoorMetadata(address?: string): DoorMetadata {
  return {
    action: "enterSemidetached",
    address,
  };
}

function tileKey(x: number, z: number) {
  return `${x}:${z}`;
}

function hasTile(x: number, z: number) {
  return availableTiles.has(tileKey(x, z));
}

function isKnownMissingTile(x: number, z: number) {
  const key = tileKey(x, z);
  return surveyedTiles.has(key) && !availableTiles.has(key);
}

function cottageTileCoordZ(tileCenterZ: number) {
  const direction = Math.sign(tileCenterZ);
  const step = Math.round((Math.abs(tileCenterZ) - COTTAGE_TILE_CENTER_OFFSET) / COTTAGE_TILE_STEP);
  return direction * (step + 1);
}

function cottageTileCenterFromCoordZ(coordZ: number) {
  return Math.sign(coordZ) * (COTTAGE_TILE_CENTER_OFFSET + (Math.abs(coordZ) - 1) * COTTAGE_TILE_STEP);
}

function headingDegreesFromCamera() {
  return ((camera.rotation.y * 180) / Math.PI + 360) % 360;
}

function headingVectorFromDegrees(headingDegrees: number) {
  const radians = (headingDegrees * Math.PI) / 180;
  const x = Math.round(Math.sin(radians));
  const z = Math.round(Math.cos(radians));

  if (Math.abs(x) >= Math.abs(z)) {
    return new Vector3(Math.sign(x), 0, 0);
  }
  return new Vector3(0, 0, Math.sign(z));
}

function markSurveyedTiles(centerX: number, centerZ: number, headingDegrees: number, lookahead: number) {
  for (let dx = -1; dx <= 1; dx += 1) {
    for (let dz = -1; dz <= 1; dz += 1) {
      surveyedTiles.add(tileKey(centerX + dx, centerZ + dz));
    }
  }

  const heading = headingVectorFromDegrees(headingDegrees);
  for (let step = 1; step <= lookahead; step += 1) {
    const lookaheadX = centerX + heading.x * (step + 1);
    const lookaheadZ = centerZ + heading.z * (step + 1);

    if (heading.x !== 0) {
      [-1, 0, 1].forEach((zOffset) => surveyedTiles.add(tileKey(lookaheadX, lookaheadZ + zOffset)));
    } else {
      [-1, 0, 1].forEach((xOffset) => surveyedTiles.add(tileKey(lookaheadX + xOffset, lookaheadZ)));
    }
  }
}

function cacheHouseNumbers(payload: RealTilesResponse) {
  const tileCoordsById = new Map<number, { x: number; z: number }>();
  payload.tiles.forEach((tile) => {
    tileCoordsById.set(tile.id, tile.coord);
  });

  const nextNumbers = new Map<number, { north: { x: number; number: number }[]; south: { x: number; number: number }[] }>();
  const nextCottageNumbers = new Map<number, { west: { z: number; number: number }[]; east: { z: number; number: number }[] }>();

  payload.buildings
    .filter((building) => building.houseNumber !== null)
    .forEach((building) => {
      const coord = tileCoordsById.get(building.tileId);
      if (!coord || building.houseNumber === null) {
        return;
      }

      if (building.modelKey === "semidetached_street_house_v2" && coord.z === 0) {
        const row = Number(building.positionZ) > 0 ? "north" : "south";
        const rowNumbers = nextNumbers.get(coord.x) ?? { north: [], south: [] };
        rowNumbers[row].push({ x: Number(building.positionX), number: building.houseNumber });
        nextNumbers.set(coord.x, rowNumbers);
      }

      if (building.modelKey === "georgian_cottage" && coord.x === COTTAGE_CROSS_CHUNK) {
        const tileCenterZ = cottageTileCenterFromCoordZ(coord.z);
        const row = Number(building.positionX) < 0 ? "west" : "east";
        const rowNumbers = nextCottageNumbers.get(tileCenterZ) ?? { west: [], east: [] };
        rowNumbers[row].push({ z: Number(building.positionZ), number: building.houseNumber });
        nextCottageNumbers.set(tileCenterZ, rowNumbers);
      }
    });

  nextNumbers.forEach((rows, chunkIndex) => {
    semidetachedHouseNumbersByChunk.set(chunkIndex, {
      north: rows.north.sort((a, b) => a.x - b.x).map((entry) => entry.number),
      south: rows.south.sort((a, b) => a.x - b.x).map((entry) => entry.number),
    });
  });

  nextCottageNumbers.forEach((rows, tileCenterZ) => {
    cottageHouseNumbersByTile.set(tileCenterZ, {
      west: rows.west.sort((a, b) => a.z - b.z).map((entry) => entry.number),
      east: rows.east.sort((a, b) => a.z - b.z).map((entry) => entry.number),
    });
  });
}

function getSemidetachedDoorNumber(chunkIndex: number, rowName: string, buildingIndex: number, doorIndex: number) {
  const row = rowName.toLowerCase() === "north" ? "north" : "south";
  const buildingNumber = semidetachedHouseNumbersByChunk.get(chunkIndex)?.[row]?.[buildingIndex];
  const doorOffset = row === "north" ? (1 - doorIndex) * 2 : doorIndex * 2;

  if (buildingNumber !== undefined) {
    return buildingNumber + doorOffset;
  }

  const chunkOffset = chunkIndex + 3;
  const rowStart = row === "north" ? 1 : 2;
  return rowStart + Math.max(0, chunkOffset) * HOUSES_PER_SIDE * 2 + buildingIndex * 4 + doorOffset;
}

function getCottageHouseNumber(tileCenterZ: number, rowName: string, cottageIndex: number) {
  const row = rowName.toLowerCase() === "west" ? "west" : "east";
  return cottageHouseNumbersByTile.get(tileCenterZ)?.[row]?.[cottageIndex] ?? null;
}

function cottageInstanceKey(tileCenterZ: number, rowName: string, cottageIndex: number) {
  return `${tileCenterZ}:${rowName.toLowerCase()}:${cottageIndex}`;
}

function semidetachedInstanceKey(chunkIndex: number, rowName: string, buildingIndex: number) {
  return `${chunkIndex}:${rowName.toLowerCase()}:${buildingIndex}`;
}

async function refreshAvailableTiles(force = false) {
  const apiTileX = currentChunkIndex;
  const apiTileZ = Math.floor(camera.position.z / CHUNK_SIZE);
  const heading = headingDegreesFromCamera();
  const headingBucket = Math.round(heading / 45) * 45;
  const requestKey = `${apiTileX}:${apiTileZ}:${headingBucket}`;

  if (!force && requestKey === lastTileFetchKey) {
    return;
  }

  lastTileFetchKey = requestKey;
  const lookahead = 2;
  markSurveyedTiles(apiTileX, apiTileZ, heading, lookahead);

  const params = new URLSearchParams({
    x: String(apiTileX * CHUNK_SIZE),
    z: String(apiTileZ * CHUNK_SIZE),
    heading: String(heading),
    lookahead: String(lookahead),
  });

  try {
    const response = await fetch(`${REALBACK_URL}?${params.toString()}`);
    if (!response.ok) {
      throw new Error(`realback returned ${response.status}`);
    }

    const payload = (await response.json()) as RealTilesResponse;
    payload.tiles.forEach((tile) => {
      availableTiles.add(tileKey(tile.coord.x, tile.coord.z));
      surveyedTiles.add(tileKey(tile.coord.x, tile.coord.z));
    });
    cacheHouseNumbers(payload);
    realbackReady = true;
    updateConstructionBarriers();
  } catch (error) {
    console.warn("Unable to fetch real tiles; keeping already loaded world data.", error);
  }
}

function addStreetSurface(parent: Mesh) {
  const boundaryX = -CHUNK_SIZE / 2;
  const ground = MeshBuilder.CreateGround(
    "Grass Plane",
    { width: CHUNK_SIZE, height: CHUNK_SIZE, subdivisions: 8 },
    scene
  );
  ground.position.y = -0.04;
  ground.material = grassMaterial;
  ground.checkCollisions = true;
  ground.parent = parent;

  const road = MeshBuilder.CreateGround(
    "Street Road",
    { width: STREET_LENGTH, height: ROAD_WIDTH, subdivisions: 2 },
    scene
  );
  road.position.y = -0.03;
  road.material = roadMaterial;
  road.checkCollisions = true;
  road.parent = parent;

  const crossRoad = MeshBuilder.CreateGround(
    "Cross Street Road",
    { width: ROAD_WIDTH, height: CHUNK_SIZE, subdivisions: 2 },
    scene
  );
  crossRoad.position.x = boundaryX;
  crossRoad.position.y = -0.029;
  crossRoad.material = roadMaterial;
  crossRoad.checkCollisions = true;
  crossRoad.parent = parent;

  const sidewalkZ = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH / 2;
  const curbZ = ROAD_WIDTH / 2 + CURB_WIDTH / 2;
  addSidewalk("North Sidewalk", sidewalkZ, parent);
  addSidewalk("South Sidewalk", -sidewalkZ, parent);
  addCurb("North Curb", curbZ, parent);
  addCurb("South Curb", -curbZ, parent);

  const crossSidewalkX = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH / 2;
  const crossCurbX = ROAD_WIDTH / 2 + CURB_WIDTH / 2;
  addCrossSidewalk("West Cross Sidewalk", boundaryX - crossSidewalkX, parent);
  addCrossSidewalk("East Cross Sidewalk", boundaryX + crossSidewalkX, parent);
  addCrossCurb("West Cross Curb", boundaryX - crossCurbX, parent);
  addCrossCurb("East Cross Curb", boundaryX + crossCurbX, parent);
}

function addSidewalk(name: string, z: number, parent: Mesh) {
  const sidewalk = MeshBuilder.CreateGround(
    name,
    { width: STREET_LENGTH, height: SIDEWALK_WIDTH, subdivisions: 2 },
    scene
  );
  sidewalk.position.y = -0.025;
  sidewalk.position.z = z;
  sidewalk.material = sidewalkMaterial;
  sidewalk.checkCollisions = true;
  sidewalk.parent = parent;
  return sidewalk;
}

function addCurb(name: string, z: number, parent: Mesh) {
  const curb = MeshBuilder.CreateBox(
    name,
    { width: STREET_LENGTH, height: CURB_HEIGHT, depth: CURB_WIDTH },
    scene
  );
  curb.position.y = CURB_HEIGHT / 2 - 0.02;
  curb.position.z = z;
  curb.material = curbMaterial;
  curb.checkCollisions = false;
  curb.parent = parent;
  return curb;
}

function addCrossSidewalk(name: string, x: number, parent: Mesh) {
  const sidewalk = MeshBuilder.CreateGround(
    name,
    { width: SIDEWALK_WIDTH, height: CHUNK_SIZE, subdivisions: 2 },
    scene
  );
  sidewalk.position.x = x;
  sidewalk.position.y = -0.024;
  sidewalk.material = sidewalkMaterial;
  sidewalk.checkCollisions = true;
  sidewalk.parent = parent;
  return sidewalk;
}

function addCrossCurb(name: string, x: number, parent: Mesh) {
  const gapHalfDepth = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH * 0.45;
  const segmentDepth = (CHUNK_SIZE - gapHalfDepth * 2) / 2;
  const segmentCenterZ = gapHalfDepth + segmentDepth / 2;

  [-segmentCenterZ, segmentCenterZ].forEach((z, index) => {
    const curb = MeshBuilder.CreateBox(
      `${name} Segment ${index + 1}`,
      { width: CURB_WIDTH, height: CURB_HEIGHT, depth: segmentDepth },
      scene
    );
    curb.position.x = x;
    curb.position.y = CURB_HEIGHT / 2 - 0.019;
    curb.position.z = z;
    curb.material = curbMaterial;
    curb.checkCollisions = false;
    curb.parent = parent;
  });
}

function createPavingTexture(name: string, uScale: number) {
  const texture = new DynamicTexture(name, { width: 512, height: 128 }, scene, false);
  const context = texture.getContext();

  context.fillStyle = "#aaa9a0";
  context.fillRect(0, 0, 512, 128);

  for (let i = 0; i < 1600; i += 1) {
    const shade = 145 + Math.floor(Math.random() * 45);
    const alpha = 0.08 + Math.random() * 0.16;
    context.fillStyle = `rgba(${shade}, ${shade}, ${shade - 8}, ${alpha})`;
    context.fillRect(Math.random() * 512, Math.random() * 128, 1 + Math.random() * 2, 1 + Math.random() * 2);
  }

  context.strokeStyle = "rgba(86, 86, 80, 0.38)";
  context.lineWidth = 2;
  for (let x = 0; x <= 512; x += 64) {
    context.beginPath();
    context.moveTo(x, 8);
    context.lineTo(x, 120);
    context.stroke();
  }

  context.strokeStyle = "rgba(235, 235, 220, 0.34)";
  context.lineWidth = 1;
  context.beginPath();
  context.moveTo(0, 12);
  context.lineTo(512, 12);
  context.moveTo(0, 116);
  context.lineTo(512, 116);
  context.stroke();

  texture.update();
  texture.uScale = uScale;
  texture.vScale = 1;
  return texture;
}

function createMediumCottageWindowDecalMaterial() {
  const texture = new DynamicTexture("Medium Cottage Window Decal Texture", { width: 256, height: 256 }, scene, false);
  const context = texture.getContext();

  context.fillStyle = "#4f5a59";
  context.fillRect(0, 0, 256, 256);

  context.fillStyle = "rgba(115, 128, 128, 0.35)";
  context.fillRect(14, 14, 228, 228);

  context.strokeStyle = "#dedbc8";
  context.lineWidth = 16;
  context.strokeRect(20, 20, 216, 216);

  context.lineWidth = 10;
  context.beginPath();
  context.moveTo(128, 22);
  context.lineTo(128, 234);
  context.moveTo(22, 128);
  context.lineTo(234, 128);
  context.stroke();

  context.lineWidth = 7;
  [80, 176].forEach((x) => {
    context.beginPath();
    context.moveTo(x, 25);
    context.lineTo(x, 235);
    context.stroke();
  });

  texture.update();

  const material = new StandardMaterial("Medium Cottage Window Decal Material", scene);
  material.diffuseTexture = texture;
  material.emissiveColor = new Color3(0.03, 0.035, 0.035);
  material.specularColor = Color3.Black();
  material.backFaceCulling = false;
  return material;
}

function createHedgeTexture() {
  const texture = new DynamicTexture("Hedge Leaf Texture", { width: 256, height: 256 }, scene, false);
  const context = texture.getContext();

  context.fillStyle = "#5f8f3b";
  context.fillRect(0, 0, 256, 256);

  for (let i = 0; i < 1800; i += 1) {
    const green = 95 + Math.floor(Math.random() * 100);
    const red = 45 + Math.floor(Math.random() * 60);
    const blue = 24 + Math.floor(Math.random() * 36);
    const x = Math.random() * 256;
    const y = Math.random() * 256;
    const radius = 1 + Math.random() * 2.6;
    context.fillStyle = `rgba(${red}, ${green}, ${blue}, ${0.28 + Math.random() * 0.38})`;
    context.beginPath();
    context.arc(x, y, radius, 0, Math.PI * 2);
    context.fill();
  }

  texture.update();
  texture.uScale = 3;
  texture.vScale = 1;
  return texture;
}

function createConstructionBrickTexture() {
  const texture = new DynamicTexture("Construction Brick Texture", { width: 512, height: 256 }, scene, false);
  const context = texture.getContext();

  context.fillStyle = "#94452c";
  context.fillRect(0, 0, 512, 256);

  const brickHeight = 32;
  const brickWidth = 86;
  context.strokeStyle = "#c9b59b";
  context.lineWidth = 4;

  for (let y = 0; y <= 256; y += brickHeight) {
    context.beginPath();
    context.moveTo(0, y);
    context.lineTo(512, y);
    context.stroke();

    const offset = (y / brickHeight) % 2 === 0 ? 0 : brickWidth / 2;
    for (let x = -offset; x <= 512; x += brickWidth) {
      context.beginPath();
      context.moveTo(x, y);
      context.lineTo(x, y + brickHeight);
      context.stroke();
    }
  }

  for (let i = 0; i < 900; i += 1) {
    const red = 115 + Math.floor(Math.random() * 60);
    const green = 45 + Math.floor(Math.random() * 38);
    const blue = 28 + Math.floor(Math.random() * 24);
    context.fillStyle = `rgba(${red}, ${green}, ${blue}, ${0.12 + Math.random() * 0.2})`;
    context.fillRect(Math.random() * 512, Math.random() * 256, 2 + Math.random() * 4, 1 + Math.random() * 3);
  }

  texture.update();
  texture.uScale = 3;
  texture.vScale = 1;
  return texture;
}

function createMediumSemidetachedBrickTexture(name = "Medium Semidetached Brick Texture") {
  const texture = new DynamicTexture(name, { width: 512, height: 512 }, scene, false);
  const context = texture.getContext();

  context.fillStyle = "#9f5943";
  context.fillRect(0, 0, 512, 512);

  const brickHeight = 22;
  const brickWidth = 72;
  context.strokeStyle = "#b8aa96";
  context.lineWidth = 2;

  for (let y = 0; y <= 512; y += brickHeight) {
    context.beginPath();
    context.moveTo(0, y);
    context.lineTo(512, y);
    context.stroke();

    const offset = (Math.floor(y / brickHeight) % 2) * (brickWidth / 2);
    for (let x = -offset; x <= 512; x += brickWidth) {
      context.beginPath();
      context.moveTo(x, y);
      context.lineTo(x, y + brickHeight);
      context.stroke();
    }
  }

  for (let i = 0; i < 1400; i += 1) {
    const red = 135 + Math.floor(Math.random() * 42);
    const green = 70 + Math.floor(Math.random() * 28);
    const blue = 50 + Math.floor(Math.random() * 20);
    context.fillStyle = `rgba(${red}, ${green}, ${blue}, ${0.08 + Math.random() * 0.16})`;
    context.fillRect(Math.random() * 512, Math.random() * 512, 2 + Math.random() * 5, 1 + Math.random() * 3);
  }

  texture.update();
  texture.uScale = 2.4;
  texture.vScale = 1.8;
  return texture;
}

function createMediumMortarOverlayTexture() {
  const texture = new DynamicTexture("Medium Semidetached Mortar Overlay Texture", { width: 512, height: 512 }, scene, false);
  const context = texture.getContext() as CanvasRenderingContext2D;

  context.clearRect(0, 0, 512, 512);
  context.strokeStyle = "rgba(168, 152, 128, 0.78)";
  context.lineWidth = 2;

  const brickHeight = 32;
  const brickWidth = 74;
  for (let y = 18; y < 500; y += brickHeight) {
    context.beginPath();
    context.moveTo(0, y);
    context.lineTo(512, y);
    context.stroke();

    const offset = (Math.floor(y / brickHeight) % 2) * (brickWidth / 2);
    for (let x = -offset; x < 512; x += brickWidth) {
      context.beginPath();
      context.moveTo(x, y - brickHeight);
      context.lineTo(x, y);
      context.stroke();
    }
  }

  texture.hasAlpha = true;
  texture.update();
  return texture;
}

function createConstructionSignMaterial() {
  if (constructionSignMaterial) {
    return constructionSignMaterial;
  }

  const texture = new DynamicTexture("Construction Sign Texture", { width: 768, height: 256 }, scene, false);
  const context = texture.getContext() as CanvasRenderingContext2D;

  context.fillStyle = "#f2e6bf";
  context.fillRect(0, 0, 768, 256);
  context.strokeStyle = "#1e180f";
  context.lineWidth = 14;
  context.strokeRect(16, 16, 736, 224);
  context.fillStyle = "#1e180f";
  context.textAlign = "center";
  context.textBaseline = "middle";
  context.font = "bold 58px Arial";
  context.fillText(CONSTRUCTION_MESSAGE, 384, 128);
  texture.update();

  const material = new StandardMaterial("Construction Sign Material", scene);
  material.diffuseTexture = texture;
  material.backFaceCulling = false;
  material.specularColor = Color3.Black();
  constructionSignMaterial = material;
  return material;
}

function makeWall(name: string, position: Vector3, dimensions: Vector3) {
  const wall = MeshBuilder.CreateBox(name, {
    width: dimensions.x,
    height: dimensions.y,
    depth: dimensions.z,
  }, scene);
  wall.position = position;
  wall.isVisible = false;
  wall.checkCollisions = true;
  staticWorldColliders.push(wall);
  return wall;
}

function addConstructionFence(name: string, position: Vector3, dimensions: Vector3, signRotationY: number) {
  const root = new Mesh(name, scene);
  root.position = position;

  const wall = MeshBuilder.CreateBox(
    `${name} Brickwork`,
    { width: dimensions.x, height: dimensions.y, depth: dimensions.z },
    scene
  );
  wall.position.y = dimensions.y / 2;
  wall.material = constructionBrickMaterial;
  wall.checkCollisions = true;
  wall.parent = root;

  const postOffset = dimensions.x > dimensions.z ? dimensions.x / 2 : dimensions.z / 2;
  const postAxis = dimensions.x > dimensions.z ? "x" : "z";
  [-postOffset, postOffset].forEach((offset, index) => {
    const post = MeshBuilder.CreateBox(
      `${name} Post ${index + 1}`,
      { width: 0.28, height: dimensions.y + 0.35, depth: 0.28 },
      scene
    );
    post.position.y = (dimensions.y + 0.35) / 2;
    if (postAxis === "x") {
      post.position.x = offset;
    } else {
      post.position.z = offset;
    }
    post.material = constructionPostMaterial;
    post.checkCollisions = true;
    post.parent = root;
  });

  const sign = MeshBuilder.CreatePlane(`${name} Sign`, { width: 4.8, height: 1.6 }, scene);
  sign.position.y = 1.85;
  sign.rotation.y = signRotationY;
  sign.material = createConstructionSignMaterial();
  sign.parent = root;

  const signOffset = dimensions.x > dimensions.z ? dimensions.z / 2 + 0.04 : dimensions.x / 2 + 0.04;
  if (dimensions.x > dimensions.z) {
    sign.position.z = signOffset;
  } else {
    sign.position.x = signOffset;
  }

  constructionBarriers.set(name, root);
  return root;
}

function updateConstructionBarriers() {
  const barrierSpecs: string[] = [];

  availableTiles.forEach((key) => {
    const [xRaw, zRaw] = key.split(":");
    const x = Number(xRaw);
    const z = Number(zRaw);

    if (z === 0) {
      if (isKnownMissingTile(x - 1, 0)) {
        barrierSpecs.push(`hedge-west:${x}`);
      }
      if (isKnownMissingTile(x + 1, 0)) {
        barrierSpecs.push(`hedge-east:${x}`);
      }
      if (x !== COTTAGE_CROSS_CHUNK && isKnownMissingTile(x, 1)) {
        barrierSpecs.push(`side-north:${x}`);
      }
      if (x !== COTTAGE_CROSS_CHUNK && isKnownMissingTile(x, -1)) {
        barrierSpecs.push(`side-south:${x}`);
      }
    }

    if (x === COTTAGE_CROSS_CHUNK && z !== 0) {
      if (z < 0 && isKnownMissingTile(COTTAGE_CROSS_CHUNK, z - 1)) {
        barrierSpecs.push(`cottage-south:${z}`);
      }
      if (z > 0 && isKnownMissingTile(COTTAGE_CROSS_CHUNK, z + 1)) {
        barrierSpecs.push(`cottage-north:${z}`);
      }
    }
  });

  const signature = barrierSpecs.sort().join("|");
  if (signature === lastConstructionSignature) {
    return;
  }

  constructionBarriers.forEach((barrier) => barrier.dispose(false, false));
  constructionBarriers.clear();
  lastConstructionSignature = signature;

  barrierSpecs.forEach((spec) => {
    const [kind, value] = spec.split(":");
    const coord = Number(value);

    if (kind === "hedge-west" || kind === "hedge-east") {
      const edgeX = coord * CHUNK_SIZE + (kind === "hedge-west" ? -CHUNK_SIZE / 2 : CHUNK_SIZE / 2);
      addConstructionFence(
        `Construction ${spec}`,
        new Vector3(edgeX, 0, 0),
        new Vector3(0.8, 3.0, HEDGE_ST_CONSTRUCTION_SPAN),
        kind === "hedge-west" ? -Math.PI / 2 : Math.PI / 2
      );
      return;
    }

    if (kind === "side-north" || kind === "side-south") {
      const sideStreetWorldX = coord * CHUNK_SIZE + COTTAGE_CROSS_LOCAL_X;
      const edgeZ = kind === "side-north" ? CHUNK_SIZE / 2 : -CHUNK_SIZE / 2;
      addConstructionFence(
        `Construction ${spec}`,
        new Vector3(sideStreetWorldX, 0, edgeZ),
        new Vector3(SIDE_STREET_CONSTRUCTION_SPAN, 3.0, 0.8),
        kind === "side-south" ? Math.PI : 0
      );
      return;
    }

    const edgeZ = cottageTileCenterFromCoordZ(coord) + (kind === "cottage-south" ? -CHUNK_SIZE / 2 : CHUNK_SIZE / 2);
    const cottageWorldX = COTTAGE_CROSS_CHUNK * CHUNK_SIZE + COTTAGE_CROSS_LOCAL_X;
    addConstructionFence(
      `Construction ${spec}`,
      new Vector3(cottageWorldX, 0, edgeZ),
      new Vector3(COTTAGE_ST_CONSTRUCTION_SPAN, 3.0, 0.8),
      kind === "cottage-south" ? Math.PI : 0
    );
  });
}

function addCylinderPart(name: string, diameter: number, height: number, position: Vector3, parent: Mesh, rotation?: Vector3) {
  const part = MeshBuilder.CreateCylinder(name, { diameter, height, tessellation: 18 }, scene);
  part.position = position;
  part.rotation = rotation ?? Vector3.Zero();
  part.material = lampIronMaterial;
  part.parent = parent;
  return part;
}

function addLampPost(name: string, x: number, z: number, facesRoad: number, parent: Mesh) {
  const poleTop = LAMP_POST_HEIGHT - 0.25;

  addCylinderPart(`${name} Base`, 0.48, 0.22, new Vector3(x, 0.11, z), parent);
  addCylinderPart(`${name} Foot Ring`, 0.32, 0.12, new Vector3(x, 0.34, z), parent);
  addCylinderPart(`${name} Pole`, 0.13, poleTop, new Vector3(x, poleTop / 2 + 0.34, z), parent);
  addCylinderPart(`${name} Upper Collar`, 0.22, 0.12, new Vector3(x, LAMP_POST_HEIGHT - 0.18, z), parent);

  const bracketZ = z - facesRoad * 0.42;
  addCylinderPart(
    `${name} Bracket Arm`,
    0.075,
    0.86,
    new Vector3(x, LAMP_POST_HEIGHT - 0.36, bracketZ),
    parent,
    new Vector3(Math.PI / 2, 0, 0)
  );
  addCylinderPart(
    `${name} Scroll Brace`,
    0.045,
    0.82,
    new Vector3(x, LAMP_POST_HEIGHT - 0.62, z - facesRoad * 0.27),
    parent,
    new Vector3(Math.PI / 3.2, 0, 0)
  );

  const finial = MeshBuilder.CreateSphere(`${name} Finial`, { diameter: 0.2, segments: 12 }, scene);
  finial.position = new Vector3(x, LAMP_POST_HEIGHT + 0.05, z);
  finial.material = lampIronMaterial;
  finial.parent = parent;

  const lanternZ = z - facesRoad * 0.9;
  const lantern = MeshBuilder.CreateBox(`${name} Lantern Glass`, { width: 0.42, height: 0.62, depth: 0.42 }, scene);
  lantern.position = new Vector3(x, LAMP_POST_HEIGHT - 0.48, lanternZ);
  lantern.material = lampGlassMaterial;
  lantern.parent = parent;

  const cap = MeshBuilder.CreateCylinder(`${name} Lantern Cap`, { diameterTop: 0.22, diameterBottom: 0.58, height: 0.22, tessellation: 4 }, scene);
  cap.position = new Vector3(x, LAMP_POST_HEIGHT - 0.06, lanternZ);
  cap.rotation.y = Math.PI / 4;
  cap.material = lampIronMaterial;
  cap.parent = parent;

  if (ENABLE_LAMP_POINT_LIGHTS) {
    const glow = new PointLight(`${name} Warm Glow`, new Vector3(x, LAMP_POST_HEIGHT - 0.48, lanternZ), scene);
    glow.diffuse = new Color3(1, 0.66, 0.28);
    glow.specular = new Color3(0.7, 0.45, 0.2);
    glow.intensity = 0.18;
    glow.range = 10;
    glow.parent = parent;
  }
}

function addSideStreetLampPost(name: string, x: number, z: number, facesRoadX: number, parent: Mesh) {
  const poleTop = LAMP_POST_HEIGHT - 0.25;

  addCylinderPart(`${name} Base`, 0.48, 0.22, new Vector3(x, 0.11, z), parent);
  addCylinderPart(`${name} Foot Ring`, 0.32, 0.12, new Vector3(x, 0.34, z), parent);
  addCylinderPart(`${name} Pole`, 0.13, poleTop, new Vector3(x, poleTop / 2 + 0.34, z), parent);
  addCylinderPart(`${name} Upper Collar`, 0.22, 0.12, new Vector3(x, LAMP_POST_HEIGHT - 0.18, z), parent);

  const bracketX = x - facesRoadX * 0.42;
  addCylinderPart(
    `${name} Bracket Arm`,
    0.075,
    0.86,
    new Vector3(bracketX, LAMP_POST_HEIGHT - 0.36, z),
    parent,
    new Vector3(0, 0, Math.PI / 2)
  );
  addCylinderPart(
    `${name} Scroll Brace`,
    0.045,
    0.82,
    new Vector3(x - facesRoadX * 0.27, LAMP_POST_HEIGHT - 0.62, z),
    parent,
    new Vector3(0, 0, Math.PI / 3.2)
  );

  const finial = MeshBuilder.CreateSphere(`${name} Finial`, { diameter: 0.2, segments: 12 }, scene);
  finial.position = new Vector3(x, LAMP_POST_HEIGHT + 0.05, z);
  finial.material = lampIronMaterial;
  finial.parent = parent;

  const lanternX = x - facesRoadX * 0.9;
  const lantern = MeshBuilder.CreateBox(`${name} Lantern Glass`, { width: 0.42, height: 0.62, depth: 0.42 }, scene);
  lantern.position = new Vector3(lanternX, LAMP_POST_HEIGHT - 0.48, z);
  lantern.material = lampGlassMaterial;
  lantern.parent = parent;

  const cap = MeshBuilder.CreateCylinder(`${name} Lantern Cap`, { diameterTop: 0.22, diameterBottom: 0.58, height: 0.22, tessellation: 4 }, scene);
  cap.position = new Vector3(lanternX, LAMP_POST_HEIGHT - 0.06, z);
  cap.rotation.y = Math.PI / 4;
  cap.material = lampIronMaterial;
  cap.parent = parent;

  if (ENABLE_LAMP_POINT_LIGHTS) {
    const glow = new PointLight(`${name} Warm Glow`, new Vector3(lanternX, LAMP_POST_HEIGHT - 0.48, z), scene);
    glow.diffuse = new Color3(1, 0.66, 0.28);
    glow.specular = new Color3(0.7, 0.45, 0.2);
    glow.intensity = 0.14;
    glow.range = 9;
    glow.parent = parent;
  }
}

function addLampPosts(parent: Mesh) {
  const lampXPositions = Array.from({ length: BUILDINGS_PER_ROW - 1 }, (_, index) => {
    return (index - (BUILDINGS_PER_ROW - 2) / 2) * HOUSE_SPACING;
  });
  const northLampZ = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH * 0.58;
  const southLampZ = -northLampZ;

  lampXPositions.forEach((x, index) => {
    addLampPost(`North Lamp ${index + 1}`, x, northLampZ, 1, parent);
    addLampPost(`South Lamp ${index + 1}`, x, southLampZ, -1, parent);
  });
}

function addDoorPaths(parent: Mesh) {
  const sidewalkOuterZ = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH;
  const pathLength = ROW_Z_OFFSET - sidewalkOuterZ - 2.2;
  const pathCenterOffset = sidewalkOuterZ + pathLength / 2;

  for (let index = 0; index < BUILDINGS_PER_ROW; index += 1) {
    const buildingX = (index - (BUILDINGS_PER_ROW - 1) / 2) * HOUSE_SPACING;
    const doorXs = [buildingX - DOOR_OFFSET_X, buildingX + DOOR_OFFSET_X];

    doorXs.forEach((doorX, doorIndex) => {
      const northPath = MeshBuilder.CreateGround(
        `North Door Path ${index + 1}.${doorIndex + 1}`,
        { width: DOOR_PATH_WIDTH, height: pathLength, subdivisions: 1 },
        scene
      );
      northPath.position = new Vector3(doorX, -0.02, pathCenterOffset);
      northPath.material = pathMaterial;
      northPath.parent = parent;

      const southPath = MeshBuilder.CreateGround(
        `South Door Path ${index + 1}.${doorIndex + 1}`,
        { width: DOOR_PATH_WIDTH, height: pathLength, subdivisions: 1 },
        scene
      );
      southPath.position = new Vector3(doorX, -0.02, -pathCenterOffset);
      southPath.material = pathMaterial;
      southPath.parent = parent;
    });
  }
}

function addCottageDoorPaths(parent: Mesh, tileCenterZ: number) {
  const sidewalkOuterX = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH;
  const pathLength = COTTAGE_ROW_X_OFFSET - sidewalkOuterX - 2.8;
  const westPathX = COTTAGE_CROSS_LOCAL_X - sidewalkOuterX - pathLength / 2;
  const eastPathX = COTTAGE_CROSS_LOCAL_X + sidewalkOuterX + pathLength / 2;
  const zPositions = getCottageStreetZPositions(tileCenterZ);

  zPositions.forEach((z, index) => {
    const westPath = MeshBuilder.CreateGround(
      `West Cottage Door Path ${index + 1}`,
      { width: pathLength, height: DOOR_PATH_WIDTH, subdivisions: 1 },
      scene
    );
    westPath.position = new Vector3(westPathX, -0.02, z);
    westPath.material = pathMaterial;
    westPath.parent = parent;

    const eastPath = MeshBuilder.CreateGround(
      `East Cottage Door Path ${index + 1}`,
      { width: pathLength, height: DOOR_PATH_WIDTH, subdivisions: 1 },
      scene
    );
    eastPath.position = new Vector3(eastPathX, -0.02, z);
    eastPath.material = pathMaterial;
    eastPath.parent = parent;
  });
}

function addCottageGardenPads(parent: Mesh, tileCenterZ: number) {
  const sidewalkOuterX = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH;
  const gardenWidth = COTTAGE_ROW_X_OFFSET - sidewalkOuterX - 1.4;
  const gardenDepth = CHUNK_SIZE;
  const westGardenX = COTTAGE_CROSS_LOCAL_X - sidewalkOuterX - gardenWidth / 2;
  const eastGardenX = COTTAGE_CROSS_LOCAL_X + sidewalkOuterX + gardenWidth / 2;

  [westGardenX, eastGardenX].forEach((x, index) => {
    const garden = MeshBuilder.CreateGround(
      `Cottage Side Garden Pad ${index + 1}`,
      { width: gardenWidth, height: gardenDepth, subdivisions: 4 },
      scene
    );
    garden.position = new Vector3(x, -0.035, tileCenterZ);
    garden.material = grassMaterial;
    garden.checkCollisions = true;
    garden.parent = parent;
  });
}

function addCottageGardenHedges(parent: Mesh, tileCenterZ: number) {
  const sidewalkOuterX = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH;
  const gardenDepth = COTTAGE_ROW_X_OFFSET - sidewalkOuterX - 2.0;
  const gardenCenterOffset = sidewalkOuterX + gardenDepth / 2;
  const frontHedgeOffset = sidewalkOuterX + HEDGE_DEPTH / 2;
  const zPositions = getCottageStreetZPositions(tileCenterZ);
  const sortedZs = [...zPositions].sort((a, b) => a - b);
  const firstBoundaryZ = sortedZs[0] - COTTAGE_SPACING / 2;
  const lastBoundaryZ = sortedZs[sortedZs.length - 1] + COTTAGE_SPACING / 2;

  [
    { name: "West", side: -1 },
    { name: "East", side: 1 },
  ].forEach((row) => {
    const gardenCenterX = COTTAGE_CROSS_LOCAL_X + row.side * (sidewalkOuterX + gardenDepth / 2);
    const frontHedgeX = COTTAGE_CROSS_LOCAL_X + row.side * frontHedgeOffset;
    const houseFaceX = COTTAGE_CROSS_LOCAL_X + row.side * (COTTAGE_ROW_X_OFFSET - 2.4);
    const backyardStartX = COTTAGE_CROSS_LOCAL_X + row.side * (COTTAGE_ROW_X_OFFSET + BACKYARD_START_OFFSET);
    const backyardCenterX = backyardStartX + row.side * BACKYARD_DEPTH / 2;
    const backyardEndX = backyardStartX + row.side * BACKYARD_DEPTH;

    for (let boundaryIndex = 0; boundaryIndex <= sortedZs.length; boundaryIndex += 1) {
      const z = firstBoundaryZ + boundaryIndex * COTTAGE_SPACING;

      addHedge(
        `${row.name} Cottage Front Divider ${tileCenterZ}.${boundaryIndex + 1}`,
        new Vector3(gardenCenterX, DIVIDER_HEDGE_HEIGHT / 2 - 0.02, z),
        new Vector3(gardenDepth, DIVIDER_HEDGE_HEIGHT, HEDGE_DEPTH),
        parent
      );
      addHedge(
        `${row.name} Cottage Backyard Divider ${tileCenterZ}.${boundaryIndex + 1}`,
        new Vector3(backyardCenterX, DIVIDER_HEDGE_HEIGHT / 2 - 0.02, z),
        new Vector3(BACKYARD_DEPTH, DIVIDER_HEDGE_HEIGHT, HEDGE_DEPTH),
        parent
      );
    }

    const hedgeSegments = [
      { start: firstBoundaryZ, end: sortedZs[0] - COTTAGE_FRONT_HEDGE_DOOR_GAP / 2 },
      ...sortedZs.slice(0, -1).map((z, index) => ({
        start: z + COTTAGE_FRONT_HEDGE_DOOR_GAP / 2,
        end: sortedZs[index + 1] - COTTAGE_FRONT_HEDGE_DOOR_GAP / 2,
      })),
      { start: sortedZs[sortedZs.length - 1] + COTTAGE_FRONT_HEDGE_DOOR_GAP / 2, end: lastBoundaryZ },
    ];

    hedgeSegments.forEach((segment, index) => {
      const hedgeLength = segment.end - segment.start;
      if (hedgeLength <= 0.4) {
        return;
      }

      addHedge(
        `${row.name} Cottage Front Hedge ${tileCenterZ}.${index + 1}`,
        new Vector3(frontHedgeX, FRONT_HEDGE_HEIGHT / 2 - 0.02, (segment.start + segment.end) / 2),
        new Vector3(HEDGE_DEPTH, FRONT_HEDGE_HEIGHT, hedgeLength),
        parent
      );
    });

    addHedge(
      `${row.name} Cottage Rear Garden Line ${tileCenterZ}`,
      new Vector3(houseFaceX, FRONT_HEDGE_HEIGHT / 2 - 0.02, tileCenterZ),
      new Vector3(HEDGE_DEPTH, FRONT_HEDGE_HEIGHT, COTTAGE_TILE_STEP),
      parent
    );
    addHedge(
      `${row.name} Cottage Backyard End ${tileCenterZ}`,
      new Vector3(backyardEndX, DIVIDER_HEDGE_HEIGHT / 2 - 0.02, tileCenterZ),
      new Vector3(HEDGE_DEPTH, DIVIDER_HEDGE_HEIGHT, COTTAGE_TILE_STEP),
      parent
    );
  });
}

function addCottageLampPosts(parent: Mesh, tileCenterZ: number) {
  const sidewalkX = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH * 0.58;
  const westLampX = COTTAGE_CROSS_LOCAL_X - sidewalkX;
  const eastLampX = COTTAGE_CROSS_LOCAL_X + sidewalkX;
  const zPositions = getCottageStreetZPositions(tileCenterZ).sort((a, b) => a - b);

  for (let index = 0; index < zPositions.length - 1; index += 1) {
    const z = (zPositions[index] + zPositions[index + 1]) / 2;
    addSideStreetLampPost(`West Cottage Lamp ${tileCenterZ}.${index + 1}`, westLampX, z, -1, parent);
    addSideStreetLampPost(`East Cottage Lamp ${tileCenterZ}.${index + 1}`, eastLampX, z, 1, parent);
  }
}

function getCottageStreetZPositions(tileCenterZ: number) {
  const localZPositions = tileCenterZ < 0 ? [38, 16, -8, -32] : [-38, -16, 8, 32];
  return localZPositions.map((z) => tileCenterZ + z);
}

function getCottageTileCenterZs() {
  const centers: number[] = [];

  for (let step = 0; step <= COTTAGE_TILE_EXTRA_COUNT; step += 1) {
    const offset = COTTAGE_TILE_CENTER_OFFSET + step * COTTAGE_TILE_STEP;
    centers.push(-offset, offset);
  }

  return centers;
}

function addCottageStreetTileSurface(parent: Mesh, tileCenterZ: number) {
  const tileGround = MeshBuilder.CreateGround(
    `Cottage Cross Tile Ground ${tileCenterZ}`,
    { width: 74, height: CHUNK_SIZE, subdivisions: 6 },
    scene
  );
  tileGround.position = new Vector3(COTTAGE_CROSS_LOCAL_X, -0.038, tileCenterZ);
  tileGround.material = grassMaterial;
  tileGround.checkCollisions = true;
  tileGround.parent = parent;

  const road = MeshBuilder.CreateGround(
    `Cottage Cross Tile Road ${tileCenterZ}`,
    { width: ROAD_WIDTH, height: CHUNK_SIZE, subdivisions: 2 },
    scene
  );
  road.position = new Vector3(COTTAGE_CROSS_LOCAL_X, -0.028, tileCenterZ);
  road.material = roadMaterial;
  road.checkCollisions = true;
  road.parent = parent;

  const sidewalkX = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH / 2;
  const curbX = ROAD_WIDTH / 2 + CURB_WIDTH / 2;
  [COTTAGE_CROSS_LOCAL_X - sidewalkX, COTTAGE_CROSS_LOCAL_X + sidewalkX].forEach((x, index) => {
    const sidewalk = MeshBuilder.CreateGround(
      `Cottage Cross Tile Sidewalk ${tileCenterZ}.${index + 1}`,
      { width: SIDEWALK_WIDTH, height: CHUNK_SIZE, subdivisions: 2 },
      scene
    );
    sidewalk.position = new Vector3(x, -0.023, tileCenterZ);
    sidewalk.material = sidewalkMaterial;
    sidewalk.checkCollisions = true;
    sidewalk.parent = parent;
  });

  [COTTAGE_CROSS_LOCAL_X - curbX, COTTAGE_CROSS_LOCAL_X + curbX].forEach((x, index) => {
    const curb = MeshBuilder.CreateBox(
      `Cottage Cross Tile Curb ${tileCenterZ}.${index + 1}`,
      { width: CURB_WIDTH, height: CURB_HEIGHT, depth: CHUNK_SIZE },
      scene
    );
    curb.position = new Vector3(x, CURB_HEIGHT / 2 - 0.019, tileCenterZ);
    curb.material = curbMaterial;
    curb.parent = parent;
  });
}

function addPreviewCottageRows(parent: Mesh, tileCenterZ: number) {
  const rows = [
    { name: "West", x: COTTAGE_CROSS_LOCAL_X - COTTAGE_ROW_X_OFFSET, rotation: -Math.PI / 2 },
    { name: "East", x: COTTAGE_CROSS_LOCAL_X + COTTAGE_ROW_X_OFFSET, rotation: Math.PI / 2 },
  ];

  rows.forEach((row) => {
    getCottageStreetZPositions(tileCenterZ).forEach((z, index) => {
      const root = new Mesh(`Preview ${row.name} Cottage ${tileCenterZ}.${index + 1}`, scene);
      root.position = new Vector3(row.x, 0, z);
      root.rotation.y = row.rotation;
      root.parent = parent;

      addCottageBox(
        `Preview ${row.name} Cottage Body ${tileCenterZ}.${index + 1}`,
        root,
        new Vector3(0, 2.85, 0),
        new Vector3(8.0, 5.7, 6.0),
        previewCottageWallMaterial
      );
      addPreviewCottageGableRoof(`Preview ${row.name} Cottage Roof ${tileCenterZ}.${index + 1}`, root);

      addCottageBox(
        `Preview ${row.name} Cottage Door ${tileCenterZ}.${index + 1}`,
        root,
        new Vector3(0, 0.95, -3.04),
        new Vector3(0.9, 1.9, 0.035),
        cottageDoorMaterial
      );

    });
  });
}

function addPreviewCottageGableRoof(name: string, parent: Mesh) {
  const width = 8.7;
  const depth = 6.45;
  const eaveY = 5.7;
  const ridgeY = 6.65;
  const halfWidth = width / 2;
  const halfDepth = depth / 2;
  const roof = new Mesh(name, scene);
  const vertexData = new VertexData();

  vertexData.positions = [
    -halfWidth, eaveY, -halfDepth,
    halfWidth, eaveY, -halfDepth,
    0, ridgeY, -halfDepth,
    -halfWidth, eaveY, halfDepth,
    halfWidth, eaveY, halfDepth,
    0, ridgeY, halfDepth,
  ];
  vertexData.indices = [
    0, 3, 5, 0, 5, 2,
    1, 2, 5, 1, 5, 4,
    0, 2, 1,
    3, 4, 5,
  ];
  vertexData.applyToMesh(roof);
  roof.material = previewCottageRoofMaterial;
  roof.parent = parent;
  return roof;
}

function shouldUseDetailedCottageTile(tileCenterZ: number) {
  const isEntryBlock = Math.abs(tileCenterZ) === COTTAGE_TILE_CENTER_OFFSET;
  return isEntryBlock || Math.abs(camera.position.z - tileCenterZ) <= COTTAGE_DETAIL_DISTANCE;
}

function addDetailedCottageRows(parent: Mesh, tileCenterZ: number) {
  const rows = [
    { name: "West", x: COTTAGE_CROSS_LOCAL_X - COTTAGE_ROW_X_OFFSET, rotation: -Math.PI / 2 },
    { name: "East", x: COTTAGE_CROSS_LOCAL_X + COTTAGE_ROW_X_OFFSET, rotation: Math.PI / 2 },
  ];

  for (const row of rows) {
    for (const [index, z] of getCottageStreetZPositions(tileCenterZ).entries()) {
      const houseNumber = getCottageHouseNumber(tileCenterZ, row.name, index);
      const key = cottageInstanceKey(tileCenterZ, row.name, index);
      const cottageRoot = addProceduralCottage(
        `${row.name} Georgian Cottage ${tileCenterZ}.${index + 1}`,
        row.x,
        z,
        row.rotation,
        parent,
        houseNumber
      );
      cottageInstances.set(key, {
        key,
        tileCenterZ,
        localX: row.x,
        localZ: z,
        cottageIndex: index,
        rowName: row.name,
        parent,
        worldPosition: new Vector3(COTTAGE_CROSS_CHUNK * CHUNK_SIZE + row.x, 0, z),
        rotation: row.rotation,
        houseNumber,
        proceduralRoot: cottageRoot,
        fullRoot: null,
        fullVisible: false,
        loading: false,
      });
      houseMeshCount += cottageRoot.getChildMeshes(false).length;
    }
  }

  addCottageGardenPads(parent, tileCenterZ);
  addCottageDoorPaths(parent, tileCenterZ);
  addCottageGardenHedges(parent, tileCenterZ);
  addCottageLampPosts(parent, tileCenterZ);
}

function createCottageTileContent(parent: Mesh, tileCenterZ: number, detailed: boolean) {
  const contentRoot = new Mesh(`Cottage Tile Content ${tileCenterZ}`, scene);
  contentRoot.parent = parent;

  if (detailed) {
    addDetailedCottageRows(contentRoot, tileCenterZ);
  } else {
    addPreviewCottageRows(contentRoot, tileCenterZ);
  }

  cottageTileContents.set(tileCenterZ, { root: contentRoot, detailed });
}

function updateCottageCrossStreetTiles() {
  const crossStreetRoot = loadedChunks.get(COTTAGE_CROSS_CHUNK);

  if (!crossStreetRoot) {
    return;
  }

  for (const tileCenterZ of getCottageTileCenterZs()) {
    const tileContent = cottageTileContents.get(tileCenterZ);
    const tileAvailable = hasTile(COTTAGE_CROSS_CHUNK, cottageTileCoordZ(tileCenterZ));

    if (!tileAvailable) {
      if (tileContent) {
        tileContent.root.dispose(false, false);
        cottageTileContents.delete(tileCenterZ);
        clearCottageInstancesForTile(tileCenterZ);
      }
      continue;
    }

    const shouldBeDetailed = shouldUseDetailedCottageTile(tileCenterZ);

    if (!tileContent) {
      addCottageStreetTileSurface(crossStreetRoot, tileCenterZ);
      createCottageTileContent(crossStreetRoot, tileCenterZ, shouldBeDetailed);
      continue;
    }

    if (tileContent.detailed === shouldBeDetailed) {
      continue;
    }

    tileContent.root.dispose(false, false);
    cottageTileContents.delete(tileCenterZ);
    clearCottageInstancesForTile(tileCenterZ);
    createCottageTileContent(crossStreetRoot, tileCenterZ, shouldBeDetailed);
  }
}

function clearCottageInstancesForTile(tileCenterZ: number) {
  Array.from(cottageInstances.entries()).forEach(([key, instance]) => {
    if (instance.tileCenterZ !== tileCenterZ) {
      return;
    }

    instance.fullRoot?.dispose(false, false);
    cottageInstances.delete(key);
  });
}

function addHedge(name: string, position: Vector3, dimensions: Vector3, parent: Mesh) {
  const hedge = MeshBuilder.CreateBox(name, {
    width: dimensions.x,
    height: dimensions.y,
    depth: dimensions.z,
  }, scene);
  hedge.position = position;
  hedge.material = hedgeMaterial;
  hedge.parent = parent;
  hedge.checkCollisions = true;
  return hedge;
}

function addGardenHedges(parent: Mesh) {
  const sidewalkOuterZ = ROAD_WIDTH / 2 + CURB_WIDTH + SIDEWALK_WIDTH;
  const gardenDepth = ROW_Z_OFFSET - sidewalkOuterZ - 2.4;
  const gardenCenterOffset = sidewalkOuterZ + gardenDepth / 2;
  const frontHedgeZ = sidewalkOuterZ + HEDGE_DEPTH / 2;
  const houseFaceZ = ROW_Z_OFFSET - 2.4;
  const plotHalfWidth = HOUSE_SPACING / 2;

  for (let index = 0; index < BUILDINGS_PER_ROW; index += 1) {
    const buildingX = (index - (BUILDINGS_PER_ROW - 1) / 2) * HOUSE_SPACING;
    const divisionXs = [
      buildingX - plotHalfWidth,
      buildingX,
      buildingX + plotHalfWidth,
    ];

    divisionXs.forEach((x, divisionIndex) => {
      addHedge(
        `North Garden Hedge ${index + 1}.${divisionIndex + 1}`,
        new Vector3(x, DIVIDER_HEDGE_HEIGHT / 2 - 0.02, gardenCenterOffset),
        new Vector3(HEDGE_DEPTH, DIVIDER_HEDGE_HEIGHT, gardenDepth),
        parent
      );
      addHedge(
        `South Garden Hedge ${index + 1}.${divisionIndex + 1}`,
        new Vector3(x, DIVIDER_HEDGE_HEIGHT / 2 - 0.02, -gardenCenterOffset),
        new Vector3(HEDGE_DEPTH, DIVIDER_HEDGE_HEIGHT, gardenDepth),
        parent
      );
    });

    const doorXs = [buildingX - DOOR_OFFSET_X, buildingX + DOOR_OFFSET_X];
    const frontSegments = [
      { start: buildingX - plotHalfWidth, end: doorXs[0] - FRONT_HEDGE_DOOR_GAP / 2 },
      { start: doorXs[1] + FRONT_HEDGE_DOOR_GAP / 2, end: buildingX + plotHalfWidth },
    ];

    frontSegments.forEach((segment, segmentIndex) => {
      const hedgeCenterX = (segment.start + segment.end) / 2;
      const hedgeWidth = segment.end - segment.start;

      addHedge(
        `North Front Hedge ${index + 1}.${segmentIndex + 1}`,
        new Vector3(hedgeCenterX, FRONT_HEDGE_HEIGHT / 2 - 0.02, frontHedgeZ),
        new Vector3(Math.max(hedgeWidth, 1.8), FRONT_HEDGE_HEIGHT, HEDGE_DEPTH),
        parent
      );
      addHedge(
        `South Front Hedge ${index + 1}.${segmentIndex + 1}`,
        new Vector3(hedgeCenterX, FRONT_HEDGE_HEIGHT / 2 - 0.02, -frontHedgeZ),
        new Vector3(Math.max(hedgeWidth, 1.8), FRONT_HEDGE_HEIGHT, HEDGE_DEPTH),
        parent
      );
    });
  }

  addHedge(
    "North Rear Hedge Line",
    new Vector3(0, FRONT_HEDGE_HEIGHT / 2 - 0.02, houseFaceZ),
    new Vector3(HOUSE_SPACING * BUILDINGS_PER_ROW, FRONT_HEDGE_HEIGHT, HEDGE_DEPTH),
    parent
  );
  addHedge(
    "South Rear Hedge Line",
    new Vector3(0, FRONT_HEDGE_HEIGHT / 2 - 0.02, -houseFaceZ),
    new Vector3(HOUSE_SPACING * BUILDINGS_PER_ROW, FRONT_HEDGE_HEIGHT, HEDGE_DEPTH),
    parent
  );
}

function addBackyardHedges(parent: Mesh) {
  const housePlotWidth = HOUSE_SPACING / 2;
  const rowWidth = HOUSE_SPACING * BUILDINGS_PER_ROW;
  const firstBoundaryX = -rowWidth / 2;
  const backyardStartZ = ROW_Z_OFFSET + BACKYARD_START_OFFSET;
  const backyardCenterZ = backyardStartZ + BACKYARD_DEPTH / 2;
  const backyardEndZ = backyardStartZ + BACKYARD_DEPTH;

  for (let boundaryIndex = 0; boundaryIndex <= HOUSE_COUNT / BUILDING_ROWS; boundaryIndex += 1) {
    const x = firstBoundaryX + boundaryIndex * housePlotWidth;

    addHedge(
      `North Backyard Divider ${boundaryIndex + 1}`,
      new Vector3(x, DIVIDER_HEDGE_HEIGHT / 2 - 0.02, backyardCenterZ),
      new Vector3(HEDGE_DEPTH, DIVIDER_HEDGE_HEIGHT, BACKYARD_DEPTH),
      parent
    );
    addHedge(
      `South Backyard Divider ${boundaryIndex + 1}`,
      new Vector3(x, DIVIDER_HEDGE_HEIGHT / 2 - 0.02, -backyardCenterZ),
      new Vector3(HEDGE_DEPTH, DIVIDER_HEDGE_HEIGHT, BACKYARD_DEPTH),
      parent
    );
  }

  addHedge(
    "North Backyard Rear Boundary",
    new Vector3(0, DIVIDER_HEDGE_HEIGHT / 2 - 0.02, backyardEndZ),
    new Vector3(rowWidth, DIVIDER_HEDGE_HEIGHT, HEDGE_DEPTH),
    parent
  );
  addHedge(
    "South Backyard Rear Boundary",
    new Vector3(0, DIVIDER_HEDGE_HEIGHT / 2 - 0.02, -backyardEndZ),
    new Vector3(rowWidth, DIVIDER_HEDGE_HEIGHT, HEDGE_DEPTH),
    parent
  );
}

function addPreviewBuildings(parent: Mesh) {
  const rows = [
    { z: ROW_Z_OFFSET, rotation: Math.PI },
    { z: -ROW_Z_OFFSET, rotation: 0 },
  ];

  rows.forEach((row, rowIndex) => {
    for (let index = 0; index < BUILDINGS_PER_ROW; index += 1) {
      const x = (index - (BUILDINGS_PER_ROW - 1) / 2) * HOUSE_SPACING;
      const building = MeshBuilder.CreateBox(
        `Preview Building ${rowIndex + 1}.${index + 1}`,
        { width: 10.8, height: 5.8, depth: 6.2 },
        scene
      );
      building.position = new Vector3(x, 2.9, row.z);
      building.rotation.y = row.rotation;
      building.material = previewBuildingMaterial;
      building.parent = parent;
      building.checkCollisions = false;

      const roof = MeshBuilder.CreateBox(
        `Preview Roof ${rowIndex + 1}.${index + 1}`,
        { width: 11.4, height: 0.65, depth: 7.0 },
        scene
      );
      roof.position = new Vector3(x, 6.15, row.z);
      roof.rotation.y = row.rotation;
      roof.material = previewRoofMaterial;
      roof.parent = parent;

      const facadeDirection = row.z > 0 ? -1 : 1;
      const facadeZ = row.z + facadeDirection * 3.16;
      const detailZOffset = facadeDirection * 0.03;
      const windowXs = [x - 3.0, x + 3.0];

      windowXs.forEach((windowX, windowIndex) => {
        const window = MeshBuilder.CreateBox(
          `Preview Window ${rowIndex + 1}.${index + 1}.${windowIndex + 1}`,
          { width: 1.45, height: 1.1, depth: 0.06 },
          scene
        );
        window.position = new Vector3(windowX, 3.9, facadeZ + detailZOffset);
        window.rotation.y = row.rotation;
        window.material = previewWindowMaterial;
        window.parent = parent;
      });

      const door = MeshBuilder.CreateBox(
        `Preview Door ${rowIndex + 1}.${index + 1}`,
        { width: 1.0, height: 2.0, depth: 0.07 },
        scene
      );
      door.position = new Vector3(x - 3.0, 1.0, facadeZ + detailZOffset);
      door.rotation.y = row.rotation;
      door.material = previewDoorMaterial;
      door.parent = parent;
    }
  });
}

function addPreviewCottageStreet(parent: Mesh) {
  getCottageTileCenterZs().forEach((tileCenterZ) => {
    if (!hasTile(COTTAGE_CROSS_CHUNK, cottageTileCoordZ(tileCenterZ))) {
      return;
    }

    addCottageStreetTileSurface(parent, tileCenterZ);
    addPreviewCottageRows(parent, tileCenterZ);
  });
}

function addPreviewChunk(chunkIndex: number) {
  if (previewChunks.has(chunkIndex) || loadedChunks.has(chunkIndex) || !hasTile(chunkIndex, 0)) {
    return;
  }

  const previewRoot = new Mesh(`Preview Street Chunk ${chunkIndex}`, scene);
  previewRoot.position.x = chunkIndex * CHUNK_SIZE;
  previewChunks.set(chunkIndex, previewRoot);

  addStreetSurface(previewRoot);
  addPreviewBuildings(previewRoot);
}

function createAddressMaterial(address: string) {
  return createStreetAddressMaterial(address, ADDRESS_STREET_NAME);
}

function createStreetAddressMaterial(address: string, streetName: string) {
  const texture = new DynamicTexture(`Address Texture ${address}`, { width: 512, height: 256 }, scene, false);
  const context = texture.getContext() as CanvasRenderingContext2D;

  context.save();
  context.translate(512, 0);
  context.scale(-1, 1);
  context.fillStyle = "#f2ead2";
  context.fillRect(0, 0, 512, 256);
  context.strokeStyle = "#2d2418";
  context.lineWidth = 12;
  context.strokeRect(10, 10, 492, 236);
  context.fillStyle = "#17120c";
  context.textAlign = "center";
  context.textBaseline = "middle";
  context.font = "bold 108px Arial";
  context.fillText(address, 256, 98);
  context.font = "bold 42px Arial";
  context.fillText(streetName, 256, 178);
  context.restore();
  texture.update();

  const material = new StandardMaterial(`Address Material ${streetName} ${address}`, scene);
  material.diffuseTexture = texture;
  material.backFaceCulling = false;
  material.specularColor = Color3.Black();
  return material;
}

function addAddressPlate(parent: Mesh, doorX: number, address: string, faceZ = 2.646) {
  const plateX = doorX + (doorX < 0 ? 0.72 : -0.72);
  const backing = MeshBuilder.CreateBox(
    `Address Plate Backing ${address}`,
    { width: 0.54, height: 0.28, depth: 0.035 },
    scene
  );
  backing.position = new Vector3(plateX, 1.72, faceZ - 0.026);
  backing.material = addressPlateBackingMaterial;
  backing.parent = parent;

  const plate = MeshBuilder.CreatePlane(
    `Address Plate ${address}`,
    { width: 0.48, height: 0.22 },
    scene
  );
  plate.position = new Vector3(plateX, 1.72, faceZ);
  plate.material = createAddressMaterial(address);
  plate.parent = parent;
}

function addDoorCollisionBlocker(parent: Mesh, doorX: number, label: string) {
  const blocker = MeshBuilder.CreateBox(
    `Door Collision Blocker ${label}`,
    { width: 1.65, height: 2.45, depth: 0.42 },
    scene
  );
  blocker.position = new Vector3(doorX, 1.22, 2.72);
  blocker.visibility = 0;
  blocker.isPickable = true;
  blocker.metadata = semidetachedDoorMetadata(label);
  blocker.checkCollisions = true;
  blocker.parent = parent;
  return blocker;
}

function setStreetWorldEnabled(enabled: boolean) {
  loadedChunks.forEach((root) => root.setEnabled(enabled));
  previewChunks.forEach((root) => root.setEnabled(enabled));
  constructionBarriers.forEach((root) => root.setEnabled(enabled));
  staticWorldColliders.forEach((mesh) => mesh.setEnabled(enabled));

  semidetachedInstances.forEach((instance) => {
    instance.fullRoot?.setEnabled(enabled);
  });

  cottageInstances.forEach((instance) => {
    instance.fullRoot?.setEnabled(enabled && instance.fullVisible);
    instance.proceduralRoot?.setEnabled(enabled && !instance.fullVisible);
  });
}

function addInteriorExitDoor(parent: Mesh) {
  const exit = MeshBuilder.CreateBox(
    "Interior Exit Door Trigger",
    { width: 1.35, height: 2.35, depth: 0.5 },
    scene
  );
  exit.parent = parent;
  exit.position = new Vector3(scaleInteriorX(-4.75), 1.18, scaleInteriorZ(4.28));
  exit.visibility = 0;
  exit.isPickable = true;
  exit.checkCollisions = false;
  exit.metadata = {
    action: "exitSemidetached",
  } satisfies DoorMetadata;
  return exit;
}

function addInteriorWallColliderBox(
  parent: Mesh,
  name: string,
  planX: number,
  planZ: number,
  planWidth: number,
  planDepth: number
) {
  const collider = MeshBuilder.CreateBox(
    name,
    {
      width: planWidth * INTERIOR_PLAN_SCALE,
      height: 2.35,
      depth: planDepth * INTERIOR_PLAN_SCALE,
    },
    scene
  );
  collider.parent = parent;
  collider.position = new Vector3(scaleInteriorX(planX), 1.175, scaleInteriorZ(planZ));
  collider.visibility = 0;
  collider.isPickable = false;
  collider.checkCollisions = true;
  return collider;
}

function addGroundFloorNavigationColliders(parent: Mesh) {
  const wallT = 0.12;
  const stairWallT = 0.24;
  const centralX = -3.9;
  const crossY = 1.5;
  const centralOpeningFront = -3.02;
  const centralOpeningBack = -2.33;
  const crossLeftOpeningStart = -4.66;
  const crossLeftOpeningEnd = -3.79;
  const crossRightOpeningStart = -2.76;
  const crossRightOpeningEnd = -1.54;

  // Keep the collision openings close to the visible plan so the kitchen wall cannot leak into the stair void.
  addInteriorWallColliderBox(
    parent,
    "Ground Floor Central Wall Front Collider",
    centralX,
    (-3.95 + centralOpeningFront) / 2,
    wallT,
    centralOpeningFront - -3.95
  );
  addInteriorWallColliderBox(
    parent,
    "Ground Floor Central Wall Back Collider",
    centralX,
    (centralOpeningBack + crossY) / 2,
    wallT,
    crossY - centralOpeningBack
  );
  addInteriorWallColliderBox(
    parent,
    "Ground Floor Kitchen Left Wall Collider",
    centralX,
    (crossY + 4.1) / 2,
    wallT,
    4.1 - crossY
  );
  addInteriorWallColliderBox(
    parent,
    "Ground Floor Stair Corridor Wall Collider",
    -4.65,
    (-2.45 + crossY) / 2,
    stairWallT,
    crossY - -2.45
  );

  addInteriorWallColliderBox(parent, "Ground Floor Cross Wall Left Collider", (-6.4 + crossLeftOpeningStart) / 2, crossY, crossLeftOpeningStart - -6.4, wallT);
  addInteriorWallColliderBox(parent, "Ground Floor Cross Wall Middle Collider", (crossLeftOpeningEnd + crossRightOpeningStart) / 2, crossY, crossRightOpeningStart - crossLeftOpeningEnd, wallT);
  addInteriorWallColliderBox(parent, "Ground Floor Cross Wall Right Collider", (crossRightOpeningEnd + 0) / 2, crossY, 0 - crossRightOpeningEnd, wallT);
}

function setInteriorCameraPose(planX: number, planZ: number, targetPlanX: number, targetPlanZ: number) {
  camera.applyGravity = false;
  camera.ellipsoid = INTERIOR_PLAYER_ELLIPSOID.clone();
  camera.position = new Vector3(scaleInteriorX(planX), INTERIOR_EYE_HEIGHT, scaleInteriorZ(planZ));
  camera.setTarget(new Vector3(scaleInteriorX(targetPlanX), INTERIOR_EYE_HEIGHT, scaleInteriorZ(targetPlanZ)));
  lastInteriorCameraPosition = camera.position.clone();
  lastInteriorSafeGroundPosition = camera.position.clone();
}

function resetInteriorCamera() {
  camera.applyGravity = false;
  camera.ellipsoid = INTERIOR_PLAYER_ELLIPSOID.clone();
  camera.position = INTERIOR_SPAWN_POSITION.clone();
  camera.setTarget(INTERIOR_LOOK_TARGET);
  lastInteriorCameraPosition = camera.position.clone();
  lastInteriorSafeGroundPosition = camera.position.clone();
  lastInteriorWallGuardEvent = null;
}

function chooseVisibleInteriorCameraPose() {
  for (const pose of INTERIOR_CAMERA_POSES) {
    setInteriorCameraPose(pose.x, pose.z, pose.targetX, pose.targetZ);
    scene.render();
    const sample = sampleCanvasCenter();
    if (sample && sample.clearPixelRatio < 0.92 && (sample.channelRange > 12 || sample.uniqueBuckets > 8)) {
      return;
    }
  }

  resetInteriorCamera();
}

function tuneInteriorImportedMesh(mesh: Mesh) {
  const name = mesh.name.toLowerCase();
  const materialName = mesh.material?.name.toLowerCase() ?? "";

  if (name.includes("window glass") || materialName.includes("window glass")) {
    const material = mesh.material as StandardMaterial | null;
    if (material) {
      material.alpha = 0.28;
      material.backFaceCulling = false;
      material.needDepthPrePass = false;
      material.forceDepthWrite = false;
    }
  }

  if (materialName.includes("soft plaster interior walls")) {
    const material = mesh.material as StandardMaterial | null;
    if (material) {
      material.backFaceCulling = false;
    }
  }

  if (name.includes("exterior view") || materialName.includes("exterior view")) {
    mesh.isPickable = false;
  }
}

async function enterSemidetachedInterior() {
  if (worldMode !== "street" || interiorLoading) {
    return;
  }

  interiorLoading = true;
  savedStreetCamera = {
    position: camera.position.clone(),
    rotation: camera.rotation.clone(),
  };

  try {
    const result = await SceneLoader.ImportMeshAsync("", "/models/", INTERIOR_MODEL, scene);
    const importedRoot = result.meshes.find((mesh) => mesh.name === "__root__") ?? result.meshes[0];
    const root = new Mesh("Semidetached Interior Map", scene);

    importedRoot.parent = root;
    importedRoot.position = Vector3.Zero();
    importedRoot.scaling = Vector3.One();
    importedRoot.rotation = Vector3.Zero();
    root.position = Vector3.Zero();

    result.meshes.forEach((mesh) => {
      if (mesh instanceof Mesh) {
        mesh.setEnabled(true);
        tuneInteriorImportedMesh(mesh);
        mesh.checkCollisions = shouldEnableHouseCollision(mesh);
      }
    });

    addInteriorExitDoor(root);
    addGroundFloorNavigationColliders(root);
    interiorRoot = root;

    setStreetWorldEnabled(false);
    scene.fogMode = Scene.FOGMODE_NONE;
    scene.clearColor.set(0.34, 0.36, 0.38, 1);
    worldMode = "semidetachedInterior";
    interiorFloorLevel = "ground";
    interiorStairAssistActive = false;
    lastInteriorCameraPosition = null;
    lastInteriorSafeGroundPosition = null;
    lastInteriorWallGuardEvent = null;

    resetInteriorCamera();
    chooseVisibleInteriorCameraPose();
  } catch (error) {
    console.warn("Unable to load semidetached interior map.", error);
    interiorRoot?.dispose(false, false);
    interiorRoot = null;
    lastInteriorCameraPosition = null;
    lastInteriorSafeGroundPosition = null;
    lastInteriorWallGuardEvent = null;
    setStreetWorldEnabled(true);
    scene.fogMode = Scene.FOGMODE_LINEAR;
    scene.clearColor.set(0.58, 0.68, 0.78, 1);
    camera.ellipsoid = STREET_PLAYER_ELLIPSOID.clone();
    if (savedStreetCamera) {
      camera.position = savedStreetCamera.position.clone();
      camera.rotation = savedStreetCamera.rotation.clone();
    }
  } finally {
    interiorLoading = false;
  }
}

function showUnityInteriorHost(metadata: DoorMetadata) {
  if (!unityInteriorHost || !unityInteriorFrame || !unityInteriorFallback || !unityInteriorStatus) {
    console.warn("Unity interior host elements are missing.");
    return;
  }

  unityInteriorHost.classList.remove("hidden");
  unityInteriorHost.setAttribute("aria-hidden", "false");
  unityInteriorFallback.classList.remove("hidden");
  unityInteriorFallback.classList.remove("door-transition-active");
  void unityInteriorFallback.offsetWidth;
  unityInteriorFallback.classList.add("door-transition-active");
  unityInteriorStatus.textContent = metadata.address ? `Opening ${metadata.address}.` : "Opening door.";

  const url = new URL(UNITY_INTERIOR_URL, window.location.origin);
  if (metadata.address) {
    url.searchParams.set("address", metadata.address);
  }
  url.searchParams.set("mode", "semidetached");
  unityInteriorFrame.src = url.toString();
}

function enterUnityInterior(metadata: DoorMetadata) {
  if (worldMode !== "street" || interiorLoading) {
    return;
  }

  savedStreetCamera = {
    position: camera.position.clone(),
    rotation: camera.rotation.clone(),
  };

  setStreetWorldEnabled(false);
  scene.fogMode = Scene.FOGMODE_NONE;
  scene.clearColor.set(0.09, 0.1, 0.11, 1);
  worldMode = "unityInterior";
  interiorFloorLevel = "ground";
  interiorStairAssistActive = false;
  lastInteriorCameraPosition = null;
  lastInteriorSafeGroundPosition = null;
  lastInteriorWallGuardEvent = null;
  camera.detachControl();
  if (document.pointerLockElement) {
    document.exitPointerLock();
  }
  renderCanvas.classList.add("hidden");
  showUnityInteriorHost(metadata);
}

function exitUnityInterior() {
  if (worldMode !== "unityInterior") {
    return;
  }

  if (unityInteriorHost && unityInteriorFrame) {
    unityInteriorFrame.src = "about:blank";
    unityInteriorHost.classList.add("hidden");
    unityInteriorHost.setAttribute("aria-hidden", "true");
  }

  setStreetWorldEnabled(true);
  scene.fogMode = Scene.FOGMODE_LINEAR;
  scene.clearColor.set(0.58, 0.68, 0.78, 1);
  worldMode = "street";
  camera.ellipsoid = STREET_PLAYER_ELLIPSOID.clone();
  renderCanvas.classList.remove("hidden");
  camera.attachControl(renderCanvas, true);

  if (savedStreetCamera) {
    camera.applyGravity = false;
    camera.position = savedStreetCamera.position.clone();
    camera.rotation = savedStreetCamera.rotation.clone();
    camera.rotation.y += Math.PI;
    const exitForward = new Vector3(Math.sin(camera.rotation.y), 0, Math.cos(camera.rotation.y));
    camera.position.addInPlace(exitForward.scale(2.2));
    camera.applyGravity = true;
  }

  suppressDoorActionsUntil = performance.now() + 900;
}

function exitSemidetachedInterior() {
  if (worldMode !== "semidetachedInterior") {
    return;
  }

  interiorRoot?.dispose(false, false);
  interiorRoot = null;
  setStreetWorldEnabled(true);
  scene.fogMode = Scene.FOGMODE_LINEAR;
  scene.clearColor.set(0.58, 0.68, 0.78, 1);
  worldMode = "street";
  interiorFloorLevel = "ground";
  interiorStairAssistActive = false;
  lastInteriorCameraPosition = null;
  lastInteriorSafeGroundPosition = null;
  lastInteriorWallGuardEvent = null;
  camera.ellipsoid = STREET_PLAYER_ELLIPSOID.clone();

  if (savedStreetCamera) {
    camera.applyGravity = false;
    camera.position = savedStreetCamera.position.clone();
    camera.rotation = savedStreetCamera.rotation.clone();
    camera.applyGravity = true;
  }
}

function getRealTestState() {
  const interiorMeshes = interiorRoot?.getChildMeshes(false) ?? [];
  const visibleInteriorMeshes = interiorMeshes.filter((mesh) => mesh.isEnabled() && mesh.isVisible).length;
  const activeInteriorMeshes = interiorMeshes.filter((mesh) => mesh.isEnabled()).length;
  const canvasSample = sampleCanvasCenter();
  const interiorBounds = getInteriorBounds(interiorMeshes);

  return {
    worldMode,
    interiorLoading,
    hasInteriorRoot: Boolean(interiorRoot),
    activeInteriorMeshes,
    visibleInteriorMeshes,
    totalMeshes: scene.meshes.length,
    activeMeshes: scene.getActiveMeshes().length,
    camera: {
      x: camera.position.x,
      y: camera.position.y,
      z: camera.position.z,
      planX: INTERIOR_PLAN_CENTER_X + (camera.position.x - INTERIOR_PLAN_CENTER_X) / INTERIOR_PLAN_SCALE,
      planZ: camera.position.z / INTERIOR_PLAN_SCALE,
      rotationY: camera.rotation.y,
    },
    clearColor: {
      r: scene.clearColor.r,
      g: scene.clearColor.g,
      b: scene.clearColor.b,
    },
    unityInterior: {
      hostVisible: Boolean(unityInteriorHost && !unityInteriorHost.classList.contains("hidden")),
      fallbackVisible: Boolean(unityInteriorFallback && !unityInteriorFallback.classList.contains("hidden")),
      frameSrc: unityInteriorFrame?.getAttribute("src") ?? "",
      canvasHidden: renderCanvas.classList.contains("hidden"),
      status: unityInteriorStatus?.textContent ?? "",
    },
    interiorBounds,
    interiorFloorLevel,
    lastInteriorWallGuardEvent,
    canvasSample,
  };
}

function getInteriorBounds(meshes: AbstractMesh[]) {
  if (meshes.length === 0) {
    return null;
  }

  const min = new Vector3(Number.POSITIVE_INFINITY, Number.POSITIVE_INFINITY, Number.POSITIVE_INFINITY);
  const max = new Vector3(Number.NEGATIVE_INFINITY, Number.NEGATIVE_INFINITY, Number.NEGATIVE_INFINITY);

  meshes.forEach((mesh) => {
    mesh.computeWorldMatrix(true);
    const bounds = mesh.getBoundingInfo().boundingBox;
    min.minimizeInPlace(bounds.minimumWorld);
    max.maximizeInPlace(bounds.maximumWorld);
  });

  return {
    min: { x: min.x, y: min.y, z: min.z },
    max: { x: max.x, y: max.y, z: max.z },
  };
}

function sampleCanvasCenter() {
  const gl = (engine as unknown as { _gl?: WebGL2RenderingContext | WebGLRenderingContext })._gl;
  if (!gl) {
    return null;
  }

  const width = Math.min(128, gl.drawingBufferWidth);
  const height = Math.min(128, gl.drawingBufferHeight);
  const x = Math.max(0, Math.floor((gl.drawingBufferWidth - width) / 2));
  const y = Math.max(0, Math.floor((gl.drawingBufferHeight - height) / 2));
  const pixels = new Uint8Array(width * height * 4);
  gl.readPixels(x, y, width, height, gl.RGBA, gl.UNSIGNED_BYTE, pixels);

  const clear = {
    r: Math.round(scene.clearColor.r * 255),
    g: Math.round(scene.clearColor.g * 255),
    b: Math.round(scene.clearColor.b * 255),
  };
  const min = [255, 255, 255];
  const max = [0, 0, 0];
  const buckets = new Set<string>();
  let clearLike = 0;

  for (let index = 0; index < pixels.length; index += 4) {
    const r = pixels[index];
    const g = pixels[index + 1];
    const b = pixels[index + 2];
    min[0] = Math.min(min[0], r);
    min[1] = Math.min(min[1], g);
    min[2] = Math.min(min[2], b);
    max[0] = Math.max(max[0], r);
    max[1] = Math.max(max[1], g);
    max[2] = Math.max(max[2], b);
    buckets.add(`${r >> 4}:${g >> 4}:${b >> 4}`);

    if (Math.abs(r - clear.r) <= 3 && Math.abs(g - clear.g) <= 3 && Math.abs(b - clear.b) <= 3) {
      clearLike += 1;
    }
  }

  return {
    width,
    height,
    channelRange: Math.max(max[0] - min[0], max[1] - min[1], max[2] - min[2]),
    uniqueBuckets: buckets.size,
    clearPixelRatio: clearLike / (width * height),
    min,
    max,
  };
}

function waitForRenderedFrames(frameCount: number) {
  return new Promise<void>((resolve) => {
    let remaining = frameCount;
    const wait = () => {
      remaining -= 1;
      if (remaining <= 0) {
        resolve();
        return;
      }
      requestAnimationFrame(wait);
    };
    requestAnimationFrame(wait);
  });
}

async function waitForCondition(timeoutMs: number, condition: () => boolean) {
  const started = performance.now();

  while (performance.now() - started < timeoutMs) {
    if (condition()) {
      return true;
    }
    await waitForRenderedFrames(10);
  }

  return condition();
}

type RuntimeInteriorSmokeResult = {
  pass: boolean;
  failures: string[];
  probes: Array<{
    name: string;
    pushed: boolean;
    crossed: boolean;
    from: { x: number; z: number; floor: "ground" | "upper" };
    to: { x: number; z: number };
    end: { x: number; y: number; z: number; floor: "ground" | "upper" };
  }>;
};

function isAcrossPlanX(point: Vector3, planX: number, direction: "east" | "west") {
  const worldX = scaleInteriorX(planX);
  return direction === "east" ? point.x > worldX : point.x < worldX;
}

function runRuntimeWallProbe(
  name: string,
  from: { x: number; z: number; floor: "ground" | "upper" },
  to: { x: number; z: number },
  wallPlanX: number,
  blockedDirection: "east" | "west"
) {
  interiorFloorLevel = from.floor;
  interiorStairAssistActive = false;
  camera.applyGravity = false;
  camera.ellipsoid = INTERIOR_PLAYER_ELLIPSOID.clone();
  camera.position = new Vector3(
    scaleInteriorX(from.x),
    from.floor === "upper" ? INTERIOR_UPPER_EYE_HEIGHT : INTERIOR_EYE_HEIGHT,
    scaleInteriorZ(from.z)
  );
  lastInteriorCameraPosition = camera.position.clone();
  lastInteriorSafeGroundPosition = camera.position.clone();

  let pushed = false;
  const startX = scaleInteriorX(from.x);
  const startZ = scaleInteriorZ(from.z);
  const targetX = scaleInteriorX(to.x);
  const targetZ = scaleInteriorZ(to.z);

  for (let step = 1; step <= 36; step += 1) {
    const t = step / 36;
    const before = camera.position.clone();
    camera.position.x = startX + (targetX - startX) * t;
    camera.position.z = startZ + (targetZ - startZ) * t;
    blockInteriorWallLeaks();
    pushed = pushed || before.subtract(camera.position).lengthSquared() > 0.000001;
  }

  const crossed = isAcrossPlanX(camera.position, wallPlanX, blockedDirection);

  return {
    name,
    pushed,
    crossed,
    from,
    to,
    end: {
      x: camera.position.x,
      y: camera.position.y,
      z: camera.position.z,
      floor: interiorFloorLevel,
    },
  };
}

async function runInteriorRuntimeWallSmoke(): Promise<RuntimeInteriorSmokeResult> {
  if (worldMode !== "semidetachedInterior") {
    await enterSemidetachedInterior();
    await waitForRenderedFrames(8);
  }

  const probes = [
    runRuntimeWallProbe("kitchen left wall blocks ground-floor shove", { x: -2.05, z: 3.05, floor: "ground" }, { x: -4.55, z: 3.05 }, -3.9, "west"),
    runRuntimeWallProbe("kitchen left wall blocks under-stairs-to-kitchen shove", { x: -4.55, z: 3.05, floor: "ground" }, { x: -2.05, z: 3.05 }, -3.9, "east"),
    runRuntimeWallProbe(
      "kitchen left wall blocks stale upper-floor state shove",
      { x: -2.05, z: 3.05, floor: "upper" },
      { x: -4.55, z: 3.05 },
      -3.9,
      "west"
    ),
  ];
  const failures = probes
    .filter((probe) => !probe.pushed || probe.crossed)
    .map((probe) => `${probe.name} failed; pushed=${probe.pushed}, crossed=${probe.crossed}.`);

  resetInteriorCamera();

  return {
    pass: failures.length === 0,
    failures,
    probes,
  };
}

type KeyboardWalkTrace = {
  key: string;
  start: ReturnType<typeof getRealTestState>;
  samples: ReturnType<typeof getRealTestState>[];
  end: ReturnType<typeof getRealTestState>;
};

function dispatchKeyboardEvent(type: "keydown" | "keyup", code: string) {
  const key = code.startsWith("Key") ? code.slice(3).toLowerCase() : code;
  const keyCodeByCode: Record<string, number> = {
    KeyW: 87,
    KeyA: 65,
    KeyS: 83,
    KeyD: 68,
    ArrowUp: 38,
    ArrowLeft: 37,
    ArrowDown: 40,
    ArrowRight: 39,
  };
  const keyCode = keyCodeByCode[code] ?? 0;
  const eventInit = {
    key,
    code,
    keyCode,
    which: keyCode,
    bubbles: true,
    cancelable: true,
    composed: true,
  };

  window.dispatchEvent(new KeyboardEvent(type, eventInit));
  document.dispatchEvent(new KeyboardEvent(type, eventInit));
  renderCanvas.dispatchEvent(new KeyboardEvent(type, eventInit));
}

async function holdKeyboardWalkKey(code: string, frames: number): Promise<KeyboardWalkTrace> {
  const samples: ReturnType<typeof getRealTestState>[] = [];
  const start = getRealTestState();

  dispatchKeyboardEvent("keydown", code);
  for (let frame = 0; frame < frames; frame += 1) {
    await waitForRenderedFrames(1);
    if (frame % 8 === 0 || frame === frames - 1) {
      samples.push(getRealTestState());
    }
  }
  dispatchKeyboardEvent("keyup", code);
  await waitForRenderedFrames(2);

  return {
    key: code,
    start,
    samples,
    end: getRealTestState(),
  };
}

function captureCanvasDataUrl() {
  scene.render();
  return renderCanvas.toDataURL("image/png");
}

function getDoorTriggerPositions(action: DoorMetadata["action"]) {
  return scene.meshes
    .filter((mesh) => {
      const metadata = mesh.metadata as DoorMetadata | undefined;
      return metadata?.action === action && mesh.isEnabled();
    })
    .map((mesh) => {
      const position = mesh.getAbsolutePosition();
      const metadata = mesh.metadata as DoorMetadata;
      return {
        name: mesh.name,
        address: metadata.address ?? null,
        x: position.x,
        y: position.y,
        z: position.z,
      };
    })
    .filter((door) => door.y > -10)
    .sort((a, b) => Vector3.Distance(camera.position, new Vector3(a.x, a.y, a.z)) - Vector3.Distance(camera.position, new Vector3(b.x, b.y, b.z)));
}

function snapshotStage(label: string) {
  return {
    label,
    state: getRealTestState(),
    image: captureCanvasDataUrl(),
  };
}

async function runKeyboardWallAttack(
  name: string,
  from: InteriorPlanPoint,
  target: InteriorPlanPoint,
  crossed: (state: ReturnType<typeof getRealTestState>) => boolean
) {
  interiorFloorLevel = "ground";
  interiorStairAssistActive = false;
  camera.applyGravity = false;
  camera.ellipsoid = INTERIOR_PLAYER_ELLIPSOID.clone();
  camera.position = new Vector3(scaleInteriorX(from.x), INTERIOR_EYE_HEIGHT, scaleInteriorZ(from.z));
  camera.setTarget(new Vector3(scaleInteriorX(target.x), INTERIOR_EYE_HEIGHT, scaleInteriorZ(target.z)));
  lastInteriorCameraPosition = camera.position.clone();
  lastInteriorSafeGroundPosition = camera.position.clone();
  lastInteriorWallGuardEvent = null;
  await waitForRenderedFrames(8);

  const before = getRealTestState();
  const trace = await holdKeyboardWalkKey("KeyW", 96);
  const after = getRealTestState();

  return {
    name,
    from,
    target,
    crossed: crossed(after),
    before,
    after,
    lastTrace: trace,
  };
}

async function walkForwardUntilTouchingWall(maxBursts = 12) {
  let previousState = getRealTestState();
  let lastTrace: KeyboardWalkTrace | null = null;

  for (let burst = 0; burst < maxBursts; burst += 1) {
    lastTrace = await holdKeyboardWalkKey("KeyW", 10);
    const state = getRealTestState();
    const moved = Math.hypot(state.camera.x - previousState.camera.x, state.camera.z - previousState.camera.z);
    const hitWall = Boolean(state.lastInteriorWallGuardEvent);

    if (hitWall && moved < 0.045) {
      return {
        touched: true,
        bursts: burst + 1,
        moved,
        state,
        lastTrace,
      };
    }

    previousState = state;
  }

  return {
    touched: false,
    bursts: maxBursts,
    moved: 0,
    state: getRealTestState(),
    lastTrace,
  };
}

async function pressControlKey(code: string, frames = 2) {
  dispatchKeyboardEvent("keydown", code);
  await waitForRenderedFrames(frames);
  dispatchKeyboardEvent("keyup", code);
  await waitForRenderedFrames(4);
}

async function runInteriorKeyboardWalkTrace() {
  await enterSemidetachedInterior();
  await waitForRenderedFrames(8);

  const traces: KeyboardWalkTrace[] = [];
  for (const code of ["KeyW", "KeyA", "KeyS", "KeyD"]) {
    resetInteriorCamera();
    await waitForRenderedFrames(4);
    traces.push(await holdKeyboardWalkKey(code, 16));
  }

  resetInteriorCamera();
  await waitForRenderedFrames(4);

  return {
    state: getRealTestState(),
    traces,
    runtimeWallSmoke: await runInteriorRuntimeWallSmoke(),
  };
}

async function runStreetToKitchenWallControlTrace() {
  if (worldMode === "semidetachedInterior") {
    exitSemidetachedInterior();
    await waitForRenderedFrames(8);
  }

  await waitForCondition(20000, () => scene.meshes.length > 20 || getDoorTriggerPositions("enterSemidetached").length > 0);
  const stages: ReturnType<typeof snapshotStage>[] = [];
  let doors = getDoorTriggerPositions("enterSemidetached");

  if (doors.length === 0) {
    availableTiles.add(tileKey(0, 0));
    surveyedTiles.add(tileKey(0, 0));
    realbackReady = true;
    await loadChunk(0);
    await waitForCondition(30000, () => getDoorTriggerPositions("enterSemidetached").length > 0);
    doors = getDoorTriggerPositions("enterSemidetached");
  }

  const door = doors[0];

  if (!door) {
    return {
      status: "fail",
      reason: "No street door trigger was available.",
      doors,
      stages,
    };
  }

  camera.applyGravity = true;
  camera.ellipsoid = STREET_PLAYER_ELLIPSOID.clone();
  camera.position = new Vector3(door.x, 1.35, door.z + 3.1);
  camera.setTarget(new Vector3(door.x, 1.25, door.z));
  await waitForRenderedFrames(8);
  stages.push(snapshotStage("street"));

  await holdKeyboardWalkKey("KeyW", 70);

  await pressControlKey("KeyF");
  await waitForRenderedFrames(40);

  if (worldMode !== "semidetachedInterior") {
    triggerNearbyDoor();
    await waitForRenderedFrames(40);
  }

  if (worldMode !== "semidetachedInterior") {
    return {
      status: "fail",
      reason: "Door controls did not enter the interior.",
      door,
      stages,
    };
  }

  setInteriorCameraPose(-4.55, -3.2, -4.3, -1.6);
  await waitForRenderedFrames(8);
  stages.push(snapshotStage("lobby"));

  camera.setTarget(new Vector3(scaleInteriorX(-6.1), INTERIOR_EYE_HEIGHT, scaleInteriorZ(-3.2)));
  await waitForRenderedFrames(8);
  stages.push(snapshotStage("lobby-facing-kitchen-wall"));

  const wallWalk = [await holdKeyboardWalkKey("KeyW", 96)];
  stages.push(snapshotStage("after-one-w-press"));

  const finalState = getRealTestState();
  const crossedKitchenWall =
    finalState.camera.planX < -5.31 ||
    wallWalk.some((walk) => walk.samples.some((sample) => sample.camera.planX < -5.31));

  return {
    status: "done",
    door,
    crossedKitchenWall,
    wallWalk,
    failures: crossedKitchenWall ? ["One W press crossed through the lobby/kitchen wall."] : [],
    finalState,
    stages,
  };
}

window.__realTest = {
  enterInterior: async () => {
    enterUnityInterior(semidetachedDoorMetadata("Smoke test house"));
    await waitForCondition(
      10000,
      () =>
        worldMode === "unityInterior" &&
        Boolean(unityInteriorHost && !unityInteriorHost.classList.contains("hidden")) &&
        Boolean(unityInteriorFrame?.getAttribute("src"))
    );
    return getRealTestState();
  },
  enterUnityInterior: async () => {
    enterUnityInterior(semidetachedDoorMetadata("Smoke test house"));
    await waitForCondition(
      10000,
      () =>
        worldMode === "unityInterior" &&
        Boolean(unityInteriorHost && !unityInteriorHost.classList.contains("hidden")) &&
        Boolean(unityInteriorFrame?.getAttribute("src"))
    );
    return getRealTestState();
  },
  exitUnityInterior: async () => {
    exitUnityInterior();
    await waitForRenderedFrames(4);
    return getRealTestState();
  },
  getState: getRealTestState,
  runInteriorNavigationSmoke: () =>
    runInteriorGroundNavigationSmoke(INTERIOR_GROUND_WALL_GUARD_RADIUS),
  runInteriorRuntimeWallSmoke,
  runInteriorKeyboardWalkTrace,
  runStreetToKitchenWallControlTrace,
};

function addRealEntrySmokeHarness() {
  if (new URLSearchParams(window.location.search).get("realEntrySmoke") !== "1") {
    return;
  }

  const result = document.createElement("pre");
  result.id = "real-entry-smoke";
  result.textContent = JSON.stringify({ status: "running" });
  document.body.appendChild(result);

  window.setTimeout(() => {
    void window.__realTest?.enterInterior()
      .then(async (state) => {
        const exitState = (await window.__realTest?.exitUnityInterior()) ?? state;
        const ok =
          state.worldMode === "unityInterior" &&
          state.unityInterior.hostVisible &&
          state.unityInterior.canvasHidden &&
          state.unityInterior.frameSrc.includes("/unity-interior/index.html") &&
          exitState.worldMode === "street" &&
          !exitState.unityInterior.hostVisible &&
          !exitState.unityInterior.canvasHidden;

        document.body.dataset.realEntrySmoke = ok ? "pass" : "fail";
        result.textContent = JSON.stringify({ status: ok ? "pass" : "fail", state, exitState });
      })
      .catch((error: unknown) => {
        document.body.dataset.realEntrySmoke = "fail";
        result.textContent = JSON.stringify({
          status: "fail",
          error: error instanceof Error ? error.message : String(error),
        });
      });
  }, 500);
}

addRealEntrySmokeHarness();

function addUnityInteriorPreviewHarness() {
  if (new URLSearchParams(window.location.search).get("unityInteriorPreview") !== "1") {
    return;
  }

  window.setTimeout(() => {
    enterUnityInterior(semidetachedDoorMetadata("Preview house"));
  }, 500);
}

addUnityInteriorPreviewHarness();

function addRealWalkSmokeHarness() {
  const mode = new URLSearchParams(window.location.search).get("realWalkSmoke");
  if (mode !== "1" && mode !== "street") {
    return;
  }

  const result = document.createElement("pre");
  result.id = "real-walk-smoke";
  result.textContent = JSON.stringify({ status: "running" });
  document.body.appendChild(result);

  window.setTimeout(() => {
    const tracePromise =
      mode === "street"
        ? window.__realTest?.runStreetToKitchenWallControlTrace()
        : window.__realTest?.runInteriorKeyboardWalkTrace();

    if (!tracePromise) {
      document.body.dataset.realWalkSmoke = "fail";
      result.textContent = JSON.stringify({ status: "fail", error: "Walk smoke harness was unavailable." });
      return;
    }

    void tracePromise
      .then((trace) => {
        document.body.dataset.realWalkSmoke = "done";
        result.textContent = JSON.stringify({ status: "done", trace });
      })
      .catch((error: unknown) => {
        document.body.dataset.realWalkSmoke = "fail";
        result.textContent = JSON.stringify({
          status: "fail",
          error: error instanceof Error ? error.message : String(error),
        });
      });
  }, 500);
}

addRealWalkSmokeHarness();

function addRealStreetWalkSmokeHarness() {
  if (new URLSearchParams(window.location.search).get("realStreetWalkSmoke") !== "1") {
    return;
  }

  const result = document.createElement("pre");
  result.id = "real-street-walk-smoke";
  result.textContent = JSON.stringify({ status: "running" });
  document.body.appendChild(result);

  window.setTimeout(() => {
    void window.__realTest?.runStreetToKitchenWallControlTrace()
      .then((trace) => {
        document.body.dataset.realStreetWalkSmoke = trace.status;
        result.textContent = JSON.stringify(trace);
      })
      .catch((error: unknown) => {
        document.body.dataset.realStreetWalkSmoke = "fail";
        result.textContent = JSON.stringify({
          status: "fail",
          error: error instanceof Error ? error.message : String(error),
        });
      });
  }, 500);
}

addRealStreetWalkSmokeHarness();

function triggerDoorAction(metadata: DoorMetadata) {
  if (performance.now() < suppressDoorActionsUntil) {
    return false;
  }

  if (metadata.action === "enterSemidetached") {
    enterUnityInterior(metadata);
    return true;
  }

  if (metadata.action === "exitSemidetached") {
    exitSemidetachedInterior();
    return true;
  }

  return false;
}

unityInteriorExit?.addEventListener("click", () => {
  exitUnityInterior();
});

window.addEventListener("message", (event) => {
  if (event.source !== unityInteriorFrame?.contentWindow) {
    return;
  }

  const data = event.data as { type?: string } | string | undefined;
  const type = typeof data === "string" ? data : data?.type;

  if (type === "unityInteriorReady" && unityInteriorFallback && unityInteriorStatus) {
    unityInteriorStatus.textContent = "Entering.";
    unityInteriorFallback.classList.add("hidden");
    unityInteriorFrame?.focus();
    return;
  }

  if (type === "exitUnityInterior") {
    exitUnityInterior();
  }
});

function handleDoorPick(mesh: AbstractMesh | null | undefined) {
  let current: AbstractMesh | null | undefined = mesh;

  while (current) {
    const metadata = current.metadata as DoorMetadata | undefined;
    if (metadata && triggerDoorAction(metadata)) {
      return true;
    }

    current = current.parent instanceof AbstractMesh ? current.parent : null;
  }

  return false;
}

function findNearbyDoorTrigger() {
  const maxDistance = worldMode === "street" ? 2.4 : 2.1;
  let nearestMesh: AbstractMesh | null = null;
  let nearestDistance = Number.POSITIVE_INFINITY;

  scene.meshes.forEach((mesh) => {
    const metadata = mesh.metadata as DoorMetadata | undefined;
    if (!metadata || !mesh.isEnabled()) {
      return;
    }

    if (worldMode === "street" && metadata.action !== "enterSemidetached") {
      return;
    }

    if (worldMode === "semidetachedInterior" && metadata.action !== "exitSemidetached") {
      return;
    }

    const position = mesh.getAbsolutePosition();
    const distance = Vector3.Distance(new Vector3(camera.position.x, 0, camera.position.z), new Vector3(position.x, 0, position.z));
    if (distance <= maxDistance && distance < nearestDistance) {
      nearestMesh = mesh;
      nearestDistance = distance;
    }
  });

  return nearestMesh;
}

function triggerNearbyDoor() {
  const trigger = findNearbyDoorTrigger();
  return trigger ? handleDoorPick(trigger) : false;
}

function addMediumWindow(name: string, parent: Mesh, x: number, y: number, z: number, rotation: number, width = 1.35, height = 1.05) {
  const root = new Mesh(name, scene);
  root.parent = parent;
  root.position = new Vector3(x, y, z);
  root.rotation.y = rotation;

  addCottageBox(`${name} Glass`, root, Vector3.Zero(), new Vector3(width, height, 0.05), semiWindowMaterial);
  addCottageBox(`${name} Top`, root, new Vector3(0, height / 2 + 0.07, -0.03), new Vector3(width + 0.18, 0.08, 0.08), cottageTrimMaterial);
  addCottageBox(`${name} Bottom`, root, new Vector3(0, -height / 2 - 0.07, -0.03), new Vector3(width + 0.24, 0.08, 0.12), cottageTrimMaterial);
  addCottageBox(`${name} Left`, root, new Vector3(-width / 2 - 0.06, 0, -0.03), new Vector3(0.08, height + 0.18, 0.08), cottageTrimMaterial);
  addCottageBox(`${name} Right`, root, new Vector3(width / 2 + 0.06, 0, -0.03), new Vector3(0.08, height + 0.18, 0.08), cottageTrimMaterial);
  addCottageBox(`${name} Vertical Muntin 1`, root, new Vector3(-width / 6, 0, -0.055), new Vector3(0.045, height, 0.06), cottageTrimMaterial);
  addCottageBox(`${name} Vertical Muntin 2`, root, new Vector3(width / 6, 0, -0.055), new Vector3(0.045, height, 0.06), cottageTrimMaterial);
  addCottageBox(`${name} Meeting Rail`, root, new Vector3(0, 0, -0.06), new Vector3(width, 0.045, 0.06), cottageTrimMaterial);
  return root;
}

function addMediumBrickLines(name: string, parent: Mesh) {
  const width = 9.16;
  const height = 5.05;
  const overlay = MeshBuilder.CreatePlane(`${name} Mortar Overlay`, { width, height }, scene);
  overlay.parent = parent;
  overlay.position = new Vector3(0, 2.9, 3.075);
  overlay.material = semiMortarOverlayMaterial;
}

function addMediumSemidetached(name: string, parent: Mesh, x: number, z: number, rotation: number, addresses: number[]) {
  const root = new Mesh(name, scene);
  root.parent = parent;
  root.position = new Vector3(x, 0, z);
  root.rotation.y = rotation;
  const doorXs = [-3, 3];
  const groundWindowXs = [-1.08, 1.08];
  const upperWindowXs = [-3, -1.08, 1.08, 3];

  addCottageBox(`${name} Body`, root, new Vector3(0, 2.72, 0), new Vector3(9.45, 5.45, 6.1), semiWallMaterial, true);
  addMediumBrickLines(name, root);
  addCottageBox(`${name} Roof`, root, new Vector3(0, 5.64, 0), new Vector3(9.95, 0.52, 6.45), semiRoofMaterial);
  addCottageBox(`${name} Eaves`, root, new Vector3(0, 5.34, 3.12), new Vector3(10.05, 0.18, 0.22), semiRoofMaterial);
  addCottageBox(`${name} Front Plinth`, root, new Vector3(0, 0.36, 3.12), new Vector3(9.55, 0.55, 0.16), curbMaterial, true);
  addCottageBox(`${name} Left Plinth`, root, new Vector3(-4.78, 0.36, 0), new Vector3(0.16, 0.55, 6.1), curbMaterial, true);
  addCottageBox(`${name} Right Plinth`, root, new Vector3(4.78, 0.36, 0), new Vector3(0.16, 0.55, 6.1), curbMaterial, true);
  addCottageBox(`${name} Party Wall Seam`, root, new Vector3(0, 2.78, 3.24), new Vector3(0.05, 5.1, 0.055), addressPlateBackingMaterial);

  doorXs.forEach((doorX, doorIndex) => {
    const address = String(addresses[doorIndex]);
    const door = addCottageBox(`${name} Door ${doorIndex + 1}`, root, new Vector3(doorX, 1.04, 3.16), new Vector3(0.92, 2.08, 0.08), semiDoorMaterial, true);
    door.isPickable = true;
    door.metadata = semidetachedDoorMetadata(address);
    addCottageBox(`${name} Door Top Frame ${doorIndex + 1}`, root, new Vector3(doorX, 2.13, 3.23), new Vector3(1.18, 0.12, 0.08), semiDoorMaterial);
    addCottageBox(`${name} Door Left Frame ${doorIndex + 1}`, root, new Vector3(doorX - 0.51, 1.07, 3.23), new Vector3(0.08, 2.12, 0.08), semiDoorMaterial);
    addCottageBox(`${name} Door Right Frame ${doorIndex + 1}`, root, new Vector3(doorX + 0.51, 1.07, 3.23), new Vector3(0.08, 2.12, 0.08), semiDoorMaterial);
    addCottageBox(`${name} Letter Plate ${doorIndex + 1}`, root, new Vector3(doorX, 0.78, 3.23), new Vector3(0.42, 0.12, 0.04), addressPlateBackingMaterial);
    addAddressPlate(root, doorX, address, 3.26);
    addDoorCollisionBlocker(root, doorX, address);
  });

  groundWindowXs.forEach((windowX, index) => {
    addMediumWindow(`${name} Ground Window ${index + 1}`, root, windowX, 2.18, 3.2, Math.PI, 1.12, 0.9);
  });

  upperWindowXs.forEach((windowX, index) => {
    addMediumWindow(`${name} Upper Window ${index + 1}`, root, windowX, 3.92, 3.2, Math.PI, 1.08, 0.96);
  });

  return root;
}

function addCottageAddressPlate(parent: Mesh, address: string) {
  const backing = MeshBuilder.CreateBox(
    `Cottage Address Plate Backing ${address}`,
    { width: 0.5, height: 0.24, depth: 0.035 },
    scene
  );
  backing.position = new Vector3(0.78, 1.6, -2.71);
  backing.material = addressPlateBackingMaterial;
  backing.parent = parent;

  const plate = MeshBuilder.CreatePlane(
    `Cottage Address Plate ${address}`,
    { width: 0.44, height: 0.2 },
    scene
  );
  plate.position = new Vector3(0.78, 1.6, -2.74);
  plate.rotation.y = Math.PI;
  plate.material = createStreetAddressMaterial(address, "Cottage Street");
  plate.parent = parent;
}

function addChunkBorders() {
  const half = CHUNK_SIZE / 2;
  const borderLength = CHUNK_SIZE * 9;
  const cottageStreetWorldX = COTTAGE_CROSS_CHUNK * CHUNK_SIZE + COTTAGE_CROSS_LOCAL_X;
  const gapWidth = 86;
  const worldMinX = -borderLength / 2;
  const worldMaxX = borderLength / 2;
  const gapMinX = cottageStreetWorldX - gapWidth / 2;
  const gapMaxX = cottageStreetWorldX + gapWidth / 2;
  const westLength = gapMinX - worldMinX;
  const eastLength = worldMaxX - gapMaxX;
  const westCenterX = worldMinX + westLength / 2;
  const eastCenterX = gapMaxX + eastLength / 2;

  makeWall("North Border West", new Vector3(westCenterX, 2, half), new Vector3(westLength, 4, 0.8));
  makeWall("North Border East", new Vector3(eastCenterX, 2, half), new Vector3(eastLength, 4, 0.8));
  makeWall("South Border West", new Vector3(westCenterX, 2, -half), new Vector3(westLength, 4, 0.8));
  makeWall("South Border East", new Vector3(eastCenterX, 2, -half), new Vector3(eastLength, 4, 0.8));
}

function isHouseGroundMesh(mesh: Mesh) {
  const name = mesh.name.toLowerCase();
  const materialName = mesh.material?.name.toLowerCase() ?? "";
  const exactGroundName = name === "ground" || name === "plane" || name.startsWith("ground.");
  const pavement = name.includes("pavement") || materialName.includes("pavement");

  if (exactGroundName || pavement) {
    return true;
  }

  mesh.computeWorldMatrix(true);
  const bounding = mesh.getBoundingInfo().boundingBox;
  const size = bounding.maximumWorld.subtract(bounding.minimumWorld);

  return size.x > 8 && size.z > 8 && size.y < 0.35;
}

function shouldEnableHouseCollision(mesh: Mesh) {
  const name = mesh.name.toLowerCase();
  const materialName = mesh.material?.name.toLowerCase() ?? "";
  const decorativeTerms = [
    "glass",
    "window",
    "muntin",
    "handle",
    "knob",
    "letter",
    "plate",
    "number",
    "trim",
    "frame",
    "door",
    "porch",
    "threshold",
    "knocker",
    "lock",
    "label",
    "text",
    "ground floor slab",
    "ground floor zone",
    "door marker",
    "ground floor central wall",
    "ground floor cross wall",
    "ground floor stair corridor wall",
    "upper floor",
    "floor tiles",
    "first floor stair landing",
    "visible stairwell opening",
    "wall panel",
    "reveal",
    "plinth",
    "ceiling plane",
    "aperture blocker",
    "exterior view",
    "smooth collision front wall",
    "smooth collision back wall",
    "smooth collision left wall",
    "smooth collision party wall",
    "interior party wall",
    "interior left exterior wall",
    "upper landing wall",
    "upper bathroom wall",
    "upper bedroom divider",
    "cabinet",
    "worktop",
    "counter",
    "cooker",
    "fridge",
    "freezer",
    "appliance",
    "table",
    "chair",
    "sofa",
    "rug",
    "console",
    "coffee",
    "bed",
    "mattress",
    "pillow",
    "wardrobe",
    "desk",
    "bath",
    "sink",
    "lavatory",
    "stair walk ramp collision",
    "stair tread",
    "handrail",
    "guard rail",
  ];

  if (decorativeTerms.some((term) => name.includes(term) || materialName.includes(term))) {
    return false;
  }

  mesh.computeWorldMatrix(true);
  const bounding = mesh.getBoundingInfo().boundingBox;
  const size = bounding.maximumWorld.subtract(bounding.minimumWorld);
  return Math.max(size.x, size.y, size.z) > 0.35;
}

async function loadStreet(parent: Mesh, chunkIndex: number) {
  const templateRoot = await ensureMediumHouseTemplate();
  const rows = [
    { name: "North", z: ROW_Z_OFFSET, rotation: Math.PI, firstNumber: 1 },
    { name: "South", z: -ROW_Z_OFFSET, rotation: 0, firstNumber: 2 },
  ];

  for (const row of rows) {
    for (let index = 0; index < BUILDINGS_PER_ROW; index += 1) {
      const x = (index - (BUILDINGS_PER_ROW - 1) / 2) * HOUSE_SPACING;
      const addresses = [-3, 3].map((_, doorIndex) => getSemidetachedDoorNumber(chunkIndex, row.name, index, doorIndex));
      const houseRoot = templateRoot.clone(`Chunk ${chunkIndex} ${row.name} Medium Building ${index + 1}`, parent, false);
      if (!houseRoot) {
        continue;
      }

      houseRoot.setEnabled(true);
      houseRoot.parent = parent;
      houseRoot.position = new Vector3(x, 0, row.z);
      houseRoot.scaling = new Vector3(HOUSE_SCALE, HOUSE_SCALE, HOUSE_SCALE);
      houseRoot.rotation = new Vector3(0, row.rotation, 0);
      houseRoot.getChildMeshes(false).forEach((mesh) => {
        mesh.setEnabled(true);
      });
      [-3, 3].forEach((doorX, doorIndex) => {
        addAddressPlate(houseRoot, doorX, String(addresses[doorIndex]));
        addDoorCollisionBlocker(houseRoot, doorX, String(addresses[doorIndex]));
      });
      houseMeshCount += houseRoot.getChildMeshes(false).length;

      const key = semidetachedInstanceKey(chunkIndex, row.name, index);
      semidetachedInstances.set(key, {
        key,
        worldPosition: new Vector3(chunkIndex * CHUNK_SIZE + x, 0, row.z),
        rotation: row.rotation,
        addresses,
        proceduralRoot: houseRoot,
        fullRoot: null,
        loading: false,
      });
    }
  }
}

async function loadCottageCrossStreet(parent: Mesh) {
  for (const tileCenterZ of getCottageTileCenterZs()) {
    if (!hasTile(COTTAGE_CROSS_CHUNK, cottageTileCoordZ(tileCenterZ))) {
      continue;
    }

    addCottageStreetTileSurface(parent, tileCenterZ);
    createCottageTileContent(parent, tileCenterZ, shouldUseDetailedCottageTile(tileCenterZ));
  }
}

function addCottageBox(name: string, parent: Mesh, position: Vector3, dimensions: Vector3, material: StandardMaterial, collisions = false) {
  const part = MeshBuilder.CreateBox(name, {
    width: dimensions.x,
    height: dimensions.y,
    depth: dimensions.z,
  }, scene);
  part.parent = parent;
  part.position = position;
  part.material = material;
  part.checkCollisions = collisions;
  return part;
}

function addCottagePlane(name: string, parent: Mesh, position: Vector3, dimensions: Vector3, material: StandardMaterial, rotationY = 0) {
  const part = MeshBuilder.CreatePlane(name, {
    width: dimensions.x,
    height: dimensions.y,
  }, scene);
  part.parent = parent;
  part.position = position;
  part.rotation.y = rotationY;
  part.material = material;
  part.checkCollisions = false;
  return part;
}

function addCottageGableWall(name: string, parent: Mesh) {
  const width = 7.6;
  const halfWidth = width / 2;
  const y = -2.62;
  const eaveY = 5.12;
  const ridgeY = 6.5;
  const gable = new Mesh(name, scene);
  const vertexData = new VertexData();

  vertexData.positions = [
    -halfWidth, eaveY, y,
    halfWidth, eaveY, y,
    0, ridgeY, y,
  ];
  vertexData.indices = [0, 1, 2];
  vertexData.normals = [];
  VertexData.ComputeNormals(vertexData.positions, vertexData.indices, vertexData.normals);
  vertexData.applyToMesh(gable);

  gable.material = cottageWallMaterial;
  gable.parent = parent;
  return gable;
}

function addCottageGableRoof(name: string, parent: Mesh) {
  const width = 8.4;
  const depth = 6.2;
  const eaveY = 5.16;
  const ridgeY = 6.72;
  const halfWidth = width / 2;
  const halfDepth = depth / 2;
  const roof = new Mesh(name, scene);
  const vertexData = new VertexData();

  vertexData.positions = [
    -halfWidth, eaveY, -halfDepth,
    halfWidth, eaveY, -halfDepth,
    0, ridgeY, -halfDepth,
    -halfWidth, eaveY, halfDepth,
    halfWidth, eaveY, halfDepth,
    0, ridgeY, halfDepth,
  ];
  vertexData.indices = [
    0, 3, 5, 0, 5, 2,
    1, 2, 5, 1, 5, 4,
    0, 2, 1,
    3, 4, 5,
  ];
  vertexData.applyToMesh(roof);
  roof.material = cottageRoofMaterial;
  roof.parent = parent;

  addCottageBox(`${name} Front Fascia`, parent, new Vector3(0, eaveY - 0.08, -halfDepth - 0.05), new Vector3(width, 0.16, 0.12), cottageRoofMaterial);
  addCottageBox(`${name} Back Fascia`, parent, new Vector3(0, eaveY - 0.08, halfDepth + 0.05), new Vector3(width, 0.16, 0.12), cottageRoofMaterial);
  addCottageBox(`${name} Ridge`, parent, new Vector3(0, ridgeY + 0.05, 0), new Vector3(0.22, 0.14, depth + 0.18), cottageRoofMaterial);
  return roof;
}

function addProceduralCottage(name: string, x: number, z: number, rotation: number, parent: Mesh, houseNumber: number | null) {
  const root = new Mesh(name, scene);
  root.parent = parent;
  root.position = new Vector3(x, 0, z);
  root.rotation.y = rotation;
  root.scaling = new Vector3(COTTAGE_SCALE, COTTAGE_SCALE, COTTAGE_SCALE);

  addCottageBox(`${name} Wall`, root, new Vector3(0, 2.6, 0), new Vector3(7.6, 5.2, 5.2), cottageWallMaterial, true);
  addCottageBox(`${name} Left Plinth`, root, new Vector3(-2.35, 0.34, -2.64), new Vector3(3.1, 0.52, 0.18), plinth_mat_alias(), true);
  addCottageBox(`${name} Right Plinth`, root, new Vector3(2.35, 0.34, -2.64), new Vector3(3.1, 0.52, 0.18), plinth_mat_alias(), true);
  addCottageGableRoof(`${name} Roof`, root);
  addCottageBox(`${name} Chimney`, root, new Vector3(-2.1, 6.28, 0.35), new Vector3(0.42, 1.1, 0.42), cottageWallMaterial);
  addCottageBox(`${name} Chimney Cap`, root, new Vector3(-2.1, 6.88, 0.35), new Vector3(0.58, 0.16, 0.58), curbMaterial);

  const windowXs = [-2.45, 0, 2.45];
  windowXs.forEach((windowX, index) => {
    addSimpleCottageWindow(`${name} Upper Window ${index + 1}`, root, windowX, 3.65, 0.95, 0.9);
  });
  [-2.45, 2.45].forEach((windowX, index) => {
    addSimpleCottageWindow(`${name} Lower Window ${index + 1}`, root, windowX, 1.45, 0.95, 0.9);
  });
  addCottageBox(`${name} Door`, root, new Vector3(0, 1.0, -2.68), new Vector3(0.86, 2.0, 0.08), cottageDoorMaterial, true);
  addCottageBox(`${name} Door Porch Left`, root, new Vector3(-0.62, 1.05, -2.98), new Vector3(0.12, 2.1, 0.12), cottageTrimMaterial, true);
  addCottageBox(`${name} Door Porch Right`, root, new Vector3(0.62, 1.05, -2.98), new Vector3(0.12, 2.1, 0.12), cottageTrimMaterial, true);
  addCottageBox(`${name} Porch Roof`, root, new Vector3(0, 2.25, -3.05), new Vector3(1.5, 0.18, 0.76), cottageRoofMaterial);
  if (houseNumber !== null) {
    addCottageAddressPlate(root, String(houseNumber));
  }
  return root;
}

function addSimpleCottageWindow(name: string, parent: Mesh, x: number, y: number, width = 0.9, height = 0.86) {
  const root = new Mesh(name, scene);
  root.parent = parent;
  root.position = new Vector3(x, y, -2.74);

  addCottageBox(`${name} Glass`, root, Vector3.Zero(), new Vector3(width, height, 0.04), mediumCottageWindowMaterial);
  addCottageBox(`${name} Top Frame`, root, new Vector3(0, height / 2 + 0.06, -0.035), new Vector3(width + 0.18, 0.08, 0.08), cottageTrimMaterial);
  addCottageBox(`${name} Bottom Frame`, root, new Vector3(0, -height / 2 - 0.06, -0.035), new Vector3(width + 0.22, 0.08, 0.1), cottageTrimMaterial);
  addCottageBox(`${name} Left Frame`, root, new Vector3(-width / 2 - 0.055, 0, -0.035), new Vector3(0.08, height + 0.18, 0.08), cottageTrimMaterial);
  addCottageBox(`${name} Right Frame`, root, new Vector3(width / 2 + 0.055, 0, -0.035), new Vector3(0.08, height + 0.18, 0.08), cottageTrimMaterial);
  addCottageBox(`${name} Left Muntin`, root, new Vector3(-width / 6, 0, -0.06), new Vector3(0.045, height, 0.06), cottageTrimMaterial);
  addCottageBox(`${name} Right Muntin`, root, new Vector3(width / 6, 0, -0.06), new Vector3(0.045, height, 0.06), cottageTrimMaterial);
  addCottageBox(`${name} Meeting Rail`, root, new Vector3(0, 0, -0.06), new Vector3(width, 0.045, 0.06), cottageTrimMaterial);
}

function addSimpleCottageSideWindow(name: string, parent: Mesh, x: number, z: number, y: number, width = 0.78, height = 0.82) {
  const side = x < 0 ? -1 : 1;
  const frameX = x + side * 0.05;
  const rotationY = Math.PI / 2;

  const root = new Mesh(name, scene);
  root.parent = parent;
  root.position = new Vector3(frameX, y, z);
  root.rotation.y = rotationY;

  addCottageBox(`${name} Glass`, root, Vector3.Zero(), new Vector3(width, height, 0.04), mediumCottageWindowMaterial);
  addCottageBox(`${name} Top Frame`, root, new Vector3(0, height / 2 + 0.055, -0.035), new Vector3(width + 0.16, 0.075, 0.08), cottageTrimMaterial);
  addCottageBox(`${name} Bottom Frame`, root, new Vector3(0, -height / 2 - 0.055, -0.035), new Vector3(width + 0.2, 0.075, 0.1), cottageTrimMaterial);
  addCottageBox(`${name} Left Frame`, root, new Vector3(-width / 2 - 0.05, 0, -0.035), new Vector3(0.075, height + 0.16, 0.08), cottageTrimMaterial);
  addCottageBox(`${name} Right Frame`, root, new Vector3(width / 2 + 0.05, 0, -0.035), new Vector3(0.075, height + 0.16, 0.08), cottageTrimMaterial);
  addCottageBox(`${name} Vertical Muntin`, root, new Vector3(0, 0, -0.06), new Vector3(0.045, height, 0.06), cottageTrimMaterial);
  addCottageBox(`${name} Meeting Rail`, root, new Vector3(0, 0, -0.06), new Vector3(width, 0.045, 0.06), cottageTrimMaterial);
}

function plinth_mat_alias() {
  return curbMaterial;
}

async function ensureHouseTemplate() {
  if (houseTemplateRoot) {
    return houseTemplateRoot;
  }

  const result = await SceneLoader.ImportMeshAsync(
    "",
    "/models/",
    "semidetached_street_house_v2.glb",
    scene
  );
  const importedRoot = result.meshes.find((mesh) => mesh.name === "__root__") ?? result.meshes[0];
  const templateRoot = new Mesh("House Template", scene);

  importedRoot.parent = templateRoot;
  importedRoot.position = Vector3.Zero();
  importedRoot.scaling = Vector3.One();
  importedRoot.rotation = Vector3.Zero();

  result.meshes.forEach((mesh) => {
    if (mesh instanceof Mesh) {
      if (isHouseGroundMesh(mesh)) {
        mesh.dispose(false, false);
        return;
      }

      mesh.checkCollisions = shouldEnableHouseCollision(mesh);
    }
  });

  templateRoot.position.y = -1000;
  templateRoot.setEnabled(false);
  houseTemplateRoot = templateRoot;
  return templateRoot;
}

async function ensureMediumHouseTemplate() {
  if (mediumHouseTemplateRoot) {
    return mediumHouseTemplateRoot;
  }

  const result = await SceneLoader.ImportMeshAsync(
    "",
    "/models/",
    "semidetached_medium.glb",
    scene
  );
  const importedRoot = result.meshes.find((mesh) => mesh.name === "__root__") ?? result.meshes[0];
  const templateRoot = new Mesh("Medium House Template", scene);

  importedRoot.parent = templateRoot;
  importedRoot.position = Vector3.Zero();
  importedRoot.scaling = Vector3.One();
  importedRoot.rotation = Vector3.Zero();

  result.meshes.forEach((mesh) => {
    if (mesh instanceof Mesh) {
      mesh.checkCollisions = shouldEnableHouseCollision(mesh);
    }
  });

  templateRoot.position.y = -1000;
  templateRoot.setEnabled(false);
  mediumHouseTemplateRoot = templateRoot;
  return templateRoot;
}

async function ensureCottageTemplate() {
  if (cottageTemplateRoot) {
    return cottageTemplateRoot;
  }

  const result = await SceneLoader.ImportMeshAsync(
    "",
    "/models/",
    "georgian_cottage.glb",
    scene
  );
  const importedRoot = result.meshes.find((mesh) => mesh.name === "__root__") ?? result.meshes[0];
  const templateRoot = new Mesh("Full Cottage Template", scene);

  importedRoot.parent = templateRoot;
  importedRoot.position = Vector3.Zero();
  importedRoot.scaling = Vector3.One();
  importedRoot.rotation = Vector3.Zero();

  result.meshes.forEach((mesh) => {
    if (mesh instanceof Mesh) {
      mesh.checkCollisions = false;
    }
  });

  templateRoot.position.y = -1000;
  templateRoot.setEnabled(false);
  cottageTemplateRoot = templateRoot;
  return templateRoot;
}

async function loadFullSemidetached(instance: SemidetachedInstance) {
  if (instance.fullRoot || instance.loading) {
    return;
  }

  instance.loading = true;
  try {
    const templateRoot = await ensureHouseTemplate();
    if (semidetachedInstances.get(instance.key) !== instance) {
      return;
    }

    const fullRoot = templateRoot.clone(`Full Semidetached ${instance.key}`, null, false);
    if (!fullRoot) {
      return;
    }

    fullRoot.setEnabled(worldMode === "street");
    fullRoot.position = instance.worldPosition.clone();
    fullRoot.rotation = new Vector3(0, instance.rotation, 0);
    fullRoot.scaling = new Vector3(HOUSE_SCALE, HOUSE_SCALE, HOUSE_SCALE);
    fullRoot.getChildMeshes(false).forEach((mesh) => {
      mesh.setEnabled(true);
      mesh.checkCollisions = false;
    });
    [-3, 3].forEach((doorX, doorIndex) => {
      const address = String(instance.addresses[doorIndex]);
      addAddressPlate(fullRoot, doorX, address);
      addDoorCollisionBlocker(fullRoot, doorX, address);
    });

    instance.fullRoot = fullRoot;
    setSemidetachedProceduralVisible(instance, false);
  } finally {
    instance.loading = false;
  }
}

function setSemidetachedProceduralVisible(instance: SemidetachedInstance, visible: boolean) {
  instance.proceduralRoot.isVisible = true;
  instance.proceduralRoot.getChildMeshes(false).forEach((mesh) => {
    mesh.isVisible = visible;
  });
}

function unloadFullSemidetached(instance: SemidetachedInstance) {
  if (!instance.fullRoot) {
    return;
  }

  instance.fullRoot.dispose(false, false);
  instance.fullRoot = null;
  setSemidetachedProceduralVisible(instance, true);
}

function updateNearbyFullSemidetached() {
  semidetachedInstances.forEach((instance) => {
    const distance = Vector3.Distance(
      new Vector3(camera.position.x, 0, camera.position.z),
      instance.worldPosition
    );

    if (distance <= SEMI_FULL_MODEL_LOAD_DISTANCE) {
      void loadFullSemidetached(instance);
      return;
    }

    if (distance >= SEMI_FULL_MODEL_UNLOAD_DISTANCE) {
      unloadFullSemidetached(instance);
    }
  });
}

async function preloadFullCottage(instance: CottageInstance) {
  if (instance.fullRoot || instance.loading) {
    return;
  }

  instance.loading = true;
  try {
    const templateRoot = await ensureCottageTemplate();
    const fullRoot = templateRoot.clone(`Full Cottage ${instance.key}`, null, false);
    if (!fullRoot) {
      return;
    }

    fullRoot.setEnabled(false);
    fullRoot.position = instance.worldPosition.clone();
    fullRoot.rotation = new Vector3(0, instance.rotation + Math.PI, 0);
    fullRoot.scaling = new Vector3(COTTAGE_FULL_SCALE, COTTAGE_FULL_SCALE, COTTAGE_FULL_SCALE);
    fullRoot.getChildMeshes(false).forEach((mesh) => {
      mesh.setEnabled(true);
      mesh.isVisible = true;
      mesh.checkCollisions = false;
    });

    instance.fullRoot = fullRoot;
    instance.fullVisible = false;
  } finally {
    instance.loading = false;
  }
}

function revealFullCottage(instance: CottageInstance) {
  if (!instance.fullRoot || instance.fullVisible || worldMode !== "street") {
    return;
  }

  instance.fullRoot.setEnabled(true);
  instance.fullVisible = true;
  instance.proceduralRoot?.setEnabled(false);
}

function concealFullCottage(instance: CottageInstance) {
  if (!instance.fullRoot || !instance.fullVisible) {
    return;
  }

  instance.fullRoot.setEnabled(false);
  instance.fullVisible = false;
  instance.proceduralRoot?.setEnabled(true);
}

function unloadFullCottage(instance: CottageInstance) {
  if (!instance.fullRoot) {
    return;
  }

  instance.fullRoot.dispose(false, false);
  instance.fullRoot = null;
  instance.fullVisible = false;
  instance.proceduralRoot?.setEnabled(true);
}

function getCottageRevealMetrics(instance: CottageInstance) {
  const cameraOffset = new Vector3(
    camera.position.x - instance.worldPosition.x,
    0,
    camera.position.z - instance.worldPosition.z
  );
  const frontNormal = new Vector3(-Math.sin(instance.rotation), 0, -Math.cos(instance.rotation));
  const alongStreet = new Vector3(Math.cos(instance.rotation), 0, -Math.sin(instance.rotation));
  const frontDistance = Vector3.Dot(cameraOffset, frontNormal);
  const lateralDistance = Math.abs(Vector3.Dot(cameraOffset, alongStreet));
  const distance = Vector3.Distance(
    new Vector3(camera.position.x, 0, camera.position.z),
    instance.worldPosition
  );

  return { distance, frontDistance, lateralDistance };
}

function shouldRevealFullCottage(instance: CottageInstance, distance: number) {
  return distance <= COTTAGE_FULL_MODEL_REVEAL_DISTANCE;
}

function getNearestCottageDebugLines() {
  if (!DEBUG_COTTAGE_MESHES || cottageInstances.size === 0) {
    return [];
  }

  const entries = Array.from(cottageInstances.values());
  const nearest = entries.reduce<CottageInstance | null>((best, instance) => {
    if (!best) {
      return instance;
    }

    return getCottageRevealMetrics(instance).distance < getCottageRevealMetrics(best).distance
      ? instance
      : best;
  }, null);

  if (!nearest) {
    return [];
  }

  const nearestMetrics = getCottageRevealMetrics(nearest);

  return [
    `Cottage ${nearest.rowName} ${nearest.houseNumber ?? "?"}`,
    `dist ${nearestMetrics.distance.toFixed(2)}`,
    `front ${nearestMetrics.frontDistance.toFixed(2)}`,
    `lateral ${nearestMetrics.lateralDistance.toFixed(2)}`,
    `full ${nearest.fullRoot ? (nearest.fullVisible ? "visible" : "preloaded") : "none"}`,
    `reveal ${shouldRevealFullCottage(nearest, nearestMetrics.distance) ? "yes" : "no"}`,
  ];
}

function updateNearbyFullCottages() {
  cottageInstances.forEach((instance) => {
    const distance = Vector3.Distance(
      new Vector3(camera.position.x, 0, camera.position.z),
      instance.worldPosition
    );

    if (distance <= COTTAGE_FULL_MODEL_PRELOAD_DISTANCE) {
      void preloadFullCottage(instance);
    }

    if (shouldRevealFullCottage(instance, distance)) {
      revealFullCottage(instance);
    } else {
      concealFullCottage(instance);
    }

    if (distance >= COTTAGE_FULL_MODEL_UNLOAD_DISTANCE) {
      unloadFullCottage(instance);
    }
  });
}

async function loadChunk(chunkIndex: number) {
  if (loadedChunks.has(chunkIndex) || loadingChunks.has(chunkIndex) || !hasTile(chunkIndex, 0)) {
    return;
  }

  const previewRoot = previewChunks.get(chunkIndex);
  if (previewRoot) {
    previewRoot.dispose(false, false);
    previewChunks.delete(chunkIndex);
  }

  loadingChunks.add(chunkIndex);
  const chunkRoot = new Mesh(`Street Chunk ${chunkIndex}`, scene);
  chunkRoot.position.x = chunkIndex * CHUNK_SIZE;
  loadedChunks.set(chunkIndex, chunkRoot);

  addStreetSurface(chunkRoot);
  addDoorPaths(chunkRoot);
  addGardenHedges(chunkRoot);
  addBackyardHedges(chunkRoot);
  addLampPosts(chunkRoot);

  try {
    await loadStreet(chunkRoot, chunkIndex);
    if (chunkIndex === COTTAGE_CROSS_CHUNK) {
      await loadCottageCrossStreet(chunkRoot);
    }
  } finally {
    loadingChunks.delete(chunkIndex);
  }
}

function unloadChunk(chunkIndex: number) {
  const chunkRoot = loadedChunks.get(chunkIndex);
  if (!chunkRoot || loadingChunks.has(chunkIndex) || getDetailedChunkIndexes().has(chunkIndex)) {
    return;
  }

  if (chunkIndex === COTTAGE_CROSS_CHUNK) {
    cottageTileContents.clear();
    cottageInstances.forEach((instance) => instance.fullRoot?.dispose(false, false));
    cottageInstances.clear();
  }

  Array.from(semidetachedInstances.entries()).forEach(([key, instance]) => {
    if (key.startsWith(`${chunkIndex}:`)) {
      instance.fullRoot?.dispose(false, false);
      semidetachedInstances.delete(key);
    }
  });

  chunkRoot.dispose(false, false);
  loadedChunks.delete(chunkIndex);
}

function unloadPreviewChunk(chunkIndex: number) {
  const previewRoot = previewChunks.get(chunkIndex);
  if (!previewRoot || getPreviewChunkIndexes(getDetailedChunkIndexes()).has(chunkIndex)) {
    return;
  }

  previewRoot.dispose(false, false);
  previewChunks.delete(chunkIndex);
}

function getDetailedChunkIndexes() {
  const detailed = new Set<number>();
  for (let index = currentChunkIndex - ACTIVE_CHUNK_RADIUS; index <= currentChunkIndex + ACTIVE_CHUNK_RADIUS; index += 1) {
    detailed.add(index);
  }

  const currentChunkStartX = currentChunkIndex * CHUNK_SIZE - CHUNK_SIZE / 2;
  const currentChunkEndX = currentChunkIndex * CHUNK_SIZE + CHUNK_SIZE / 2;
  const distanceToLeftJunction = Math.abs(camera.position.x - currentChunkStartX);
  const distanceToRightJunction = Math.abs(camera.position.x - currentChunkEndX);

  if (distanceToLeftJunction <= JUNCTION_DETAIL_DISTANCE) {
    detailed.add(currentChunkIndex - 1);
  }

  if (distanceToRightJunction <= JUNCTION_DETAIL_DISTANCE) {
    detailed.add(currentChunkIndex + 1);
  }

  return detailed;
}

function getPreviewChunkIndexes(detailed: Set<number>) {
  const preview = new Set<number>();
  for (let index = currentChunkIndex - PREVIEW_CHUNK_RADIUS; index <= currentChunkIndex + PREVIEW_CHUNK_RADIUS; index += 1) {
    if (!detailed.has(index)) {
      preview.add(index);
    }
  }

  return preview;
}

function updateChunkWindow() {
  currentChunkIndex = Math.floor((camera.position.x + CHUNK_SIZE / 2) / CHUNK_SIZE);
  void refreshAvailableTiles();

  if (!realbackReady) {
    return;
  }

  const detailedChunks = getDetailedChunkIndexes();
  const previewChunkIndexes = getPreviewChunkIndexes(detailedChunks);

  detailedChunks.forEach((index) => {
    if (hasTile(index, 0)) {
      void loadChunk(index);
    }
  });

  previewChunkIndexes.forEach((index) => {
    if (hasTile(index, 0)) {
      addPreviewChunk(index);
    }
  });

  Array.from(loadedChunks.keys()).forEach((chunkIndex) => {
    unloadChunk(chunkIndex);
  });
  Array.from(previewChunks.keys()).forEach((chunkIndex) => {
    unloadPreviewChunk(chunkIndex);
  });

  updateCottageCrossStreetTiles();
  updateNearbyFullCottages();
  updateNearbyFullSemidetached();
  updateConstructionBarriers();
}

function addHud() {
  const hud = document.createElement("div");
  hud.className = "hud";
  hud.innerHTML = "<strong>Street draft</strong><br>Move with W/A/S/D, X, or arrow keys. Q/E turn the camera. Mouse turns too.";
  document.body.appendChild(hud);
}

function addFinanceWidget() {
  const returnTo = window.location.href;
  const brickbackLoginUrl = `${BRICKBACK_BASE_URL}/auth/real-login?returnTo=${encodeURIComponent(returnTo)}`;
  const brickbackSignupUrl = `${BRICKBACK_BASE_URL}/register-form?returnTo=${encodeURIComponent(returnTo)}`;

  const widget = document.createElement("div");
  widget.className = "finance-widget finance-widget-guest";
  widget.setAttribute("aria-live", "polite");
  widget.innerHTML = `
    <button class="finance-toggle" type="button" aria-expanded="false">
      <span class="finance-coin-stack" aria-hidden="true">
        <span class="finance-coin finance-coin-back"></span>
        <span class="finance-coin finance-coin-front"></span>
      </span>
      <span class="finance-label">Coin balance</span>
      <strong class="finance-balance">0</strong>
      <span class="finance-caret" aria-hidden="true">v</span>
    </button>
    <div class="finance-menu hidden" role="menu">
      <a class="finance-menu-item finance-auth-item" href="${brickbackLoginUrl}" target="brickback-login" role="menuitem">Login</a>
      <a class="finance-menu-item finance-auth-item" href="${brickbackSignupUrl}" target="brickback-login" role="menuitem">Sign up</a>
      <a class="finance-menu-item finance-account-item hidden" href="${BRICKBACK_BASE_URL}/profile" target="brickback-profile" role="menuitem">Profile</a>
      <button class="finance-menu-item finance-account-item hidden" type="button" role="menuitem">Sign out</button>
    </div>
  `;
  document.body.appendChild(widget);

  const balance = widget.querySelector<HTMLElement>(".finance-balance");
  const toggle = widget.querySelector<HTMLButtonElement>(".finance-toggle");
  const menu = widget.querySelector<HTMLElement>(".finance-menu");
  const authItems = widget.querySelectorAll<HTMLAnchorElement>(".finance-auth-item");
  const accountItems = widget.querySelectorAll<HTMLElement>(".finance-account-item");
  const signOut = widget.querySelector<HTMLButtonElement>(".finance-menu button.finance-account-item");

  const setAuthenticatedWidget = (authenticated: boolean) => {
    widget.classList.toggle("finance-widget-guest", !authenticated);
    authItems.forEach((item) => item.classList.toggle("hidden", authenticated));
    accountItems.forEach((item) => item.classList.toggle("hidden", !authenticated));
    if (!authenticated && balance) {
      balance.textContent = "0";
    }
  };

  const setBalanceUnits = (balanceUnits: number) => {
    if (!Number.isFinite(balanceUnits)) {
      return;
    }
    const displayValue = String(Math.trunc(balanceUnits));
    window.localStorage.setItem(BALANCE_STORAGE_KEY, displayValue);
    if (balance) {
      balance.textContent = displayValue;
    }
  };

  const showCachedBalance = () => {
    const cachedBalance = window.localStorage.getItem(BALANCE_STORAGE_KEY);
    if (cachedBalance && balance) {
      balance.textContent = cachedBalance;
      return true;
    }
    return false;
  };

  const notice = document.createElement("div");
  notice.className = "welcome-package-notice hidden";
  notice.innerHTML = `
    <strong>Residential welcome package</strong>
    <span>Your first coins are ready. Visit your profile when you want the details.</span>
    <a href="${BRICKBACK_BASE_URL}/profile" target="brickback-profile">Open profile</a>
  `;
  document.body.appendChild(notice);

  const residencyWelcome = document.createElement("div");
  residencyWelcome.className = "residency-welcome-overlay hidden";
  residencyWelcome.setAttribute("aria-hidden", "true");
  residencyWelcome.innerHTML = `
    <div class="residency-welcome-panel" role="dialog" aria-modal="true" aria-labelledby="residency-welcome-title">
      <span class="residency-welcome-kicker">Residential welcome package</span>
      <strong id="residency-welcome-title">Welcome to the city</strong>
      <p class="residency-welcome-message"></p>
      <div class="residency-welcome-actions">
        <a href="${BRICKBACK_BASE_URL}/profile" target="brickback-profile">Visit profile</a>
        <button type="button">Start exploring</button>
      </div>
    </div>
  `;
  document.body.appendChild(residencyWelcome);

  const setMenuOpen = (open: boolean) => {
    menu?.classList.toggle("hidden", !open);
    toggle?.setAttribute("aria-expanded", String(open));
  };

  const hideResidencyWelcome = () => {
    residencyWelcome.classList.add("hidden");
    residencyWelcome.setAttribute("aria-hidden", "true");
    renderCanvas.focus();
  };

  const showResidencyWelcome = (summary: FinanceSummary) => {
    const message = residencyWelcome.querySelector<HTMLParagraphElement>(".residency-welcome-message");
    if (message) {
      message.textContent =
        `Thanks for choosing our city for your residency. We are very excited to have you here, and we are giving you a residential welcome package of ${summary.residentialWelcomePackageUnits} coins. You can now rent or buy a home, find a job, or start a business.`;
    }

    residencyWelcome.classList.remove("hidden");
    residencyWelcome.setAttribute("aria-hidden", "false");

    if (document.pointerLockElement === renderCanvas) {
      document.exitPointerLock();
    }
  };

  window.addEventListener("brickback-show-residency-welcome", (event: Event) => {
    const summary = (event as BrickbackShowResidencyWelcomeEvent).detail?.summary;
    if (!summary) {
      return;
    }

    if (balance) {
      setBalanceUnits(summary.balanceUnits);
    }
    setAuthenticatedWidget(true);
    window.localStorage.setItem(`${RESIDENCY_WELCOME_STORAGE_PREFIX}${summary.ownerUuid}`, "true");
    showResidencyWelcome(summary);
  });

  const showGuestUi = () => {
    setAuthenticatedWidget(false);
    setMenuOpen(false);
    hideResidencyWelcome();
  };

  const refreshFinance = async () => {
    const appBelievesAuthenticated = window.localStorage.getItem(AUTH_STORAGE_KEY) === "true";
    const hasCachedBalance = showCachedBalance();
    if (appBelievesAuthenticated) {
      widget.classList.remove("hidden");
      if (!hasCachedBalance && balance && balance.textContent === "0") {
        balance.textContent = "...";
      }
      setAuthenticatedWidget(true);
    }

    if (!appBelievesAuthenticated) {
      showGuestUi();
    }

    try {
      const response = await fetch(`${BRICKBACK_BASE_URL}/finance/me`, {
        cache: "no-store",
        credentials: "include",
        headers: {
          "Accept": "application/json",
        },
      });

      if (!response.ok) {
        throw new Error(`finance summary returned ${response.status}`);
      }

      const summary = (await response.json()) as FinanceSummary;
      window.localStorage.setItem(AUTH_STORAGE_KEY, "true");
      setBalanceUnits(summary.balanceUnits);
      setAuthenticatedWidget(true);

      const welcomeSeenKey = `${WELCOME_PACKAGE_STORAGE_PREFIX}${summary.ownerUuid}`;
      const residencyWelcomeSeenKey = `${RESIDENCY_WELCOME_STORAGE_PREFIX}${summary.ownerUuid}`;
      if (
        summary.residentialWelcomePackageGranted &&
        window.localStorage.getItem(welcomeSeenKey) !== "true"
      ) {
        notice.classList.remove("hidden");
        window.localStorage.setItem(welcomeSeenKey, "true");
        window.setTimeout(() => notice.classList.add("hidden"), 9000);
      }
      let residencyWelcomeShown = false;
      if (
        summary.residentialWelcomePackageGranted &&
        window.localStorage.getItem(residencyWelcomeSeenKey) !== "true"
      ) {
        window.localStorage.setItem(residencyWelcomeSeenKey, "true");
        showResidencyWelcome(summary);
        residencyWelcomeShown = true;
      }

      window.dispatchEvent(new CustomEvent("brickback-finance-summary", {
        detail: {
          summary,
          residencyWelcomeShown,
        },
      }));
    } catch (error) {
      if (appBelievesAuthenticated) {
        setAuthenticatedWidget(true);
        if (!showCachedBalance() && balance && balance.textContent === "0") {
          balance.textContent = "...";
        }
      } else {
        showGuestUi();
      }
      console.warn("Unable to load finance summary.", error);
    }
  };

  const signOutUser = () => {
    window.localStorage.removeItem(AUTH_STORAGE_KEY);
    window.localStorage.removeItem(BALANCE_STORAGE_KEY);
    showGuestUi();

    const returnTo = window.location.href;
    const logoutUrl = `${BRICKBACK_BASE_URL}/auth/real-logout?returnTo=${encodeURIComponent(returnTo)}`;
    window.open(logoutUrl, "brickback-logout", "popup,width=480,height=420");
  };

  toggle?.addEventListener("click", () => {
    setMenuOpen(menu?.classList.contains("hidden") ?? false);
  });

  signOut?.addEventListener("click", signOutUser);
  authItems.forEach((link) => {
    link.addEventListener("click", (event) => {
      event.preventDefault();
      setMenuOpen(false);
      window.open(link.href, "brickback-login", "popup,width=520,height=720");
    });
  });

  residencyWelcome.querySelector("button")?.addEventListener("click", hideResidencyWelcome);
  residencyWelcome.querySelector("a")?.addEventListener("click", hideResidencyWelcome);

  document.addEventListener("click", (event) => {
    if (!widget.contains(event.target as Node)) {
      setMenuOpen(false);
    }
  });

  window.addEventListener("message", (event) => {
    if (event.origin === BRICKBACK_ORIGIN && event.data?.type === "brickback-login-complete") {
      window.localStorage.setItem(AUTH_STORAGE_KEY, "true");
      const message = event.data as BrickbackLoginCompleteMessage;
      if (typeof message.balanceUnits === "number") {
        setBalanceUnits(message.balanceUnits);
      } else {
        showCachedBalance();
      }
      setAuthenticatedWidget(true);
      void refreshFinance();
    }

    if (event.origin === BRICKBACK_ORIGIN && event.data?.type === "brickback-logout-complete") {
      window.localStorage.removeItem(AUTH_STORAGE_KEY);
      window.localStorage.removeItem(BALANCE_STORAGE_KEY);
      showGuestUi();
    }

    if (event.origin === BRICKBACK_ORIGIN && event.data?.type === "brickback-finance-balance-updated") {
      const message = event.data as BrickbackFinanceBalanceUpdatedMessage;
      if (typeof message.balanceUnits === "number") {
        window.localStorage.setItem(AUTH_STORAGE_KEY, "true");
        setBalanceUnits(message.balanceUnits);
        setAuthenticatedWidget(true);
      }
      void refreshFinance();
    }
  });

  window.addEventListener("focus", () => {
    void refreshFinance();
  });

  void refreshFinance();
  window.setInterval(() => {
    void refreshFinance();
  }, 30000);
}

function addCottageDebugLegend() {
  if (!DEBUG_COTTAGE_MESHES) {
    return;
  }

  const legend = document.createElement("div");
  legend.className = "debug-legend";
  legend.innerHTML = [
    "<strong>Cottage mesh debug</strong>",
    "<span><b class=\"red\"></b>Full GLB gable walls</span>",
    "<span><b class=\"yellow\"></b>Full GLB attic windows</span>",
    "<span><b class=\"cyan\"></b>Full GLB window sills</span>",
    "<span><b class=\"orange\"></b>Full GLB roof tile/ridge edges</span>",
  ].join("");
  document.body.appendChild(legend);
}

function addMetricsPanel() {
  const metrics = document.createElement("div");
  metrics.className = "metrics";
  metrics.textContent = "Loading scene...";
  document.body.appendChild(metrics);

  let frames = 0;
  let lastUpdate = performance.now();
  let fpsTotal = 0;

  scene.onBeforeRenderObservable.add(() => {
    frames += 1;
    fpsTotal += engine.getFps();

    const now = performance.now();
    if (now - lastUpdate < 200) {
      return;
    }

    const avgFps = Math.round(fpsTotal / frames);
    const interiorDebugLines = getInteriorDebugMetricLines();
    metrics.innerHTML = [
      `FPS ${avgFps}`,
      `Active ${scene.getActiveMeshes().length}`,
      `Meshes ${scene.meshes.length}`,
      `Chunk ${currentChunkIndex}`,
      `Detailed chunks ${loadedChunks.size}`,
      `Preview chunks ${previewChunks.size}`,
      `Junction overlap ${loadedChunks.size > ACTIVE_CHUNK_RADIUS * 2 + 1 ? "on" : "off"}`,
      `Buildings ${loadedChunks.size * BUILDING_COUNT}`,
      `Houses ${loadedChunks.size * HOUSE_COUNT}`,
      ...interiorDebugLines,
      ...getNearestCottageDebugLines(),
    ].join("<br>");

    frames = 0;
    fpsTotal = 0;
    lastUpdate = now;
  });
}

function formatDebugNumber(value: number | undefined | null) {
  return typeof value === "number" && Number.isFinite(value) ? value.toFixed(3) : "n/a";
}

function formatDebugPoint(point: { x: number | null; z: number | null }) {
  return `${formatDebugNumber(point.x)}, ${formatDebugNumber(point.z)}`;
}

function getInteriorDebugMetricLines() {
  if (worldMode !== "semidetachedInterior") {
    return [];
  }

  const planPoint = getInteriorCameraPlanPoint();
  const forwardX = Math.sin(camera.rotation.y);
  const forwardZ = Math.cos(camera.rotation.y);
  const nearestWall = getNearestInteriorWall(planPoint);
  const source = lastInteriorWallGuardEvent
    ? "custom wall guard"
    : lastInteriorBoundsEvent
      ? "play bounds"
      : "none/mesh";
  const lines = [
    "--- Interior debug ---",
    `mode ${worldMode}`,
    `floor ${interiorFloorLevel}`,
    `plan ${formatDebugPoint(planPoint)}`,
    `world ${formatDebugNumber(camera.position.x)}, ${formatDebugNumber(camera.position.y)}, ${formatDebugNumber(camera.position.z)}`,
    `rotY ${formatDebugNumber(camera.rotation.y)}`,
    `fwd ${formatDebugNumber(forwardX)}, ${formatDebugNumber(forwardZ)}`,
    `radius ${formatDebugNumber(INTERIOR_GROUND_WALL_GUARD_RADIUS)}`,
    `ellipsoid ${formatDebugNumber(camera.ellipsoid.x)}, ${formatDebugNumber(camera.ellipsoid.y)}, ${formatDebugNumber(camera.ellipsoid.z)}`,
    `source ${source}`,
  ];

  if (nearestWall) {
    lines.push(
      `nearest ${nearestWall.name}`,
      `nearDist ${formatDebugNumber(nearestWall.distance)}`,
      `nearRect x ${formatDebugNumber(nearestWall.xMin)}..${formatDebugNumber(nearestWall.xMax)}`,
      `nearRect z ${formatDebugNumber(nearestWall.zMin)}..${formatDebugNumber(nearestWall.zMax)}`
    );
  }

  if (lastInteriorWallGuardEvent) {
    lines.push(
      `lastHit ${lastInteriorWallGuardEvent.wallName ?? "unknown"}`,
      `hitKind ${lastInteriorWallGuardEvent.kind}`,
      `attempt ${formatDebugPoint(lastInteriorWallGuardEvent.attemptedPlan)}`,
      `resolved ${formatDebugPoint(lastInteriorWallGuardEvent.resolvedPlan)}`,
      `previous ${formatDebugPoint(lastInteriorWallGuardEvent.previousPlan)}`
    );
  } else {
    lines.push("lastHit none");
  }

  if (lastInteriorBoundsEvent) {
    lines.push(
      `boundsAttempt ${formatDebugPoint(lastInteriorBoundsEvent.attemptedPlan)}`,
      `boundsResolved ${formatDebugPoint(lastInteriorBoundsEvent.resolvedPlan)}`
    );
  }

  return lines;
}

function distanceToBarrier(cameraPosition: Vector3, barrier: Mesh) {
  let nearestDistance = Number.POSITIVE_INFINITY;
  const meshes = barrier.getChildMeshes(false);

  meshes.forEach((mesh: AbstractMesh) => {
    mesh.computeWorldMatrix(true);
    const bounds = mesh.getBoundingInfo().boundingBox;
    const min = bounds.minimumWorld;
    const max = bounds.maximumWorld;
    const closestX = Math.max(min.x, Math.min(cameraPosition.x, max.x));
    const closestZ = Math.max(min.z, Math.min(cameraPosition.z, max.z));
    const distance = Math.hypot(cameraPosition.x - closestX, cameraPosition.z - closestZ);
    nearestDistance = Math.min(nearestDistance, distance);
  });

  return nearestDistance;
}

function addDevelopmentPrompt() {
  const returnUrl = new URL(window.location.href);
  returnUrl.searchParams.set("develop", "quarter");
  const returnTo = returnUrl.toString();
  const brickbackLoginUrl = `${BRICKBACK_BASE_URL}/auth/real-login?returnTo=${encodeURIComponent(returnTo)}`;
  const brickbackSignupUrl = `${BRICKBACK_BASE_URL}/register-form?returnTo=${encodeURIComponent(returnTo)}`;

  const prompt = document.createElement("div");
  prompt.className = "development-prompt hidden";
  prompt.innerHTML = `
    <span>Development opportunity, do you want to build here?</span>
    <a href="${brickbackLoginUrl}">Start building</a>
  `;
  document.body.appendChild(prompt);

  const overlay = document.createElement("div");
  overlay.className = "login-overlay hidden";
  overlay.setAttribute("aria-hidden", "true");
  overlay.innerHTML = `
    <button class="login-close" type="button" aria-label="Close login overlay">X</button>
    <div class="login-panel" role="dialog" aria-modal="true" aria-labelledby="login-panel-title">
      <strong id="login-panel-title">Brickback login</strong>
      <p>Sign in with Brickback to start developing this tile.</p>
      <div class="login-actions">
        <a class="brickback-auth-link" href="${brickbackLoginUrl}" target="brickback-login">Login</a>
        <a class="brickback-auth-link" href="${brickbackSignupUrl}" target="brickback-login">or sign up</a>
      </div>
    </div>
  `;
  document.body.appendChild(overlay);

  const developmentWorkspace = document.createElement("div");
  developmentWorkspace.className = "development-workspace hidden";
  developmentWorkspace.setAttribute("aria-hidden", "true");
  developmentWorkspace.innerHTML = `
    <button class="workspace-close" type="button" aria-label="Close development view">X</button>
    <div class="workspace-panel" role="dialog" aria-modal="true" aria-labelledby="workspace-title">
      <span class="workspace-kicker">Hedge st quarter</span>
      <strong id="workspace-title">Develop this quarter</strong>
      <p>You are signed in with Brickback. Choose a plot, reserve a unit, and start shaping this block.</p>
      <div class="workspace-actions">
        <button type="button">Reserve highlighted plot</button>
        <button type="button">Open design notes</button>
      </div>
    </div>
  `;
  document.body.appendChild(developmentWorkspace);

  const cta = prompt.querySelector<HTMLAnchorElement>("a");
  const close = overlay.querySelector<HTMLButtonElement>(".login-close");
  const panelTitle = overlay.querySelector<HTMLElement>("#login-panel-title");
  const panelText = overlay.querySelector<HTMLParagraphElement>(".login-panel p");
  const authLinks = overlay.querySelectorAll<HTMLAnchorElement>(".brickback-auth-link");
  const workspaceClose = developmentWorkspace.querySelector<HTMLButtonElement>(".workspace-close");

  const resetLoginPanel = () => {
    if (panelTitle) {
      panelTitle.textContent = "Brickback login";
    }
    if (panelText) {
      panelText.textContent = "Sign in with Brickback to start developing this tile.";
    }
  };

  const hideLoginOverlay = () => {
    overlay.classList.add("hidden");
    overlay.setAttribute("aria-hidden", "true");
  };

  const showDevelopmentWorkspace = () => {
    prompt.classList.add("hidden");
    hideLoginOverlay();
    developmentWorkspace.classList.remove("hidden");
    developmentWorkspace.setAttribute("aria-hidden", "false");

    if (document.pointerLockElement === renderCanvas) {
      document.exitPointerLock();
    }
  };

  const openLoginOverlay = () => {
    if (window.localStorage.getItem(AUTH_STORAGE_KEY) === "true") {
      showDevelopmentWorkspace();
      return;
    }

    if (document.pointerLockElement === renderCanvas) {
      document.exitPointerLock();
    }

    prompt.classList.add("hidden");
    resetLoginPanel();
    overlay.classList.remove("hidden");
    overlay.setAttribute("aria-hidden", "false");
  };

  const closeLoginOverlay = () => {
    hideLoginOverlay();
    resetLoginPanel();
    renderCanvas.focus();
  };

  const closeDevelopmentWorkspace = () => {
    developmentWorkspace.classList.add("hidden");
    developmentWorkspace.setAttribute("aria-hidden", "true");
    renderCanvas.focus();
  };

  const showRegistrationGreeting = (message: BrickbackRegistrationCompleteMessage) => {
    const packageUnits = message.welcomePackageUnits ?? 100;
    prompt.classList.add("hidden");
    overlay.classList.remove("hidden");
    overlay.setAttribute("aria-hidden", "false");

    if (panelTitle) {
      panelTitle.textContent = "Welcome to the neighbourhood";
    }
    if (panelText) {
      panelText.textContent =
        `Your residential welcome package is ready: ${packageUnits} coins. Verify your email, then log in to open your profile and start developing.`;
    }

    if (document.pointerLockElement === renderCanvas) {
      document.exitPointerLock();
    }
  };

  const showEmailVerificationRequired = () => {
    window.localStorage.removeItem(AUTH_STORAGE_KEY);
    prompt.classList.add("hidden");
    developmentWorkspace.classList.add("hidden");
    developmentWorkspace.setAttribute("aria-hidden", "true");
    overlay.classList.remove("hidden");
    overlay.setAttribute("aria-hidden", "false");

    if (panelTitle) {
      panelTitle.textContent = "Verify your email";
    }
    if (panelText) {
      panelText.textContent = "Use the verification link we sent to your email, then log in again to receive your residential welcome package.";
    }

    if (document.pointerLockElement === renderCanvas) {
      document.exitPointerLock();
    }
  };

  const waitForFinanceWelcomeDecision = () => new Promise<boolean>((resolve) => {
    const timeout = window.setTimeout(() => {
      window.removeEventListener("brickback-finance-summary", onFinanceSummary as EventListener);
      resolve(false);
    }, 2200);

    const onFinanceSummary = (event: Event) => {
      window.clearTimeout(timeout);
      window.removeEventListener("brickback-finance-summary", onFinanceSummary as EventListener);
      resolve(Boolean((event as BrickbackFinanceSummaryEvent).detail?.residencyWelcomeShown));
    };

    window.addEventListener("brickback-finance-summary", onFinanceSummary as EventListener);
  });

  const shouldOpenDevelopmentAfterLogin = (message: BrickbackLoginCompleteMessage) => {
    try {
      const loginReturnTo = new URL(message.returnTo || window.location.href);
      return loginReturnTo.searchParams.get("develop") === "quarter";
    } catch {
      return false;
    }
  };

  cta?.addEventListener("click", (event) => {
    event.preventDefault();
    openLoginOverlay();
  });
  close?.addEventListener("click", closeLoginOverlay);
  workspaceClose?.addEventListener("click", closeDevelopmentWorkspace);
  authLinks.forEach((link) => {
    link.addEventListener("click", (event) => {
      event.preventDefault();
      window.open(link.href, "brickback-login", "popup,width=520,height=720");
    });
  });

  window.addEventListener("message", (event) => {
    if (event.origin !== BRICKBACK_ORIGIN) {
      return;
    }

    if (event.data?.type === "brickback-registration-complete") {
      showRegistrationGreeting(event.data as BrickbackRegistrationCompleteMessage);
      return;
    }

    if (event.data?.type === "brickback-login-blocked") {
      const message = event.data as BrickbackLoginBlockedMessage;
      if (message.reason === "email-not-verified") {
        showEmailVerificationRequired();
      }
      return;
    }

    if (event.data?.type === "brickback-login-complete") {
      const message = event.data as BrickbackLoginCompleteMessage;
      window.localStorage.setItem(AUTH_STORAGE_KEY, "true");
      prompt.classList.add("hidden");
      hideLoginOverlay();
      developmentWorkspace.classList.add("hidden");
      developmentWorkspace.setAttribute("aria-hidden", "true");
      resetLoginPanel();
      if (message.showResidencyWelcome && message.ownerUuid) {
        const packageUnits = message.residentialWelcomePackageUnits ?? 100;
        window.dispatchEvent(new CustomEvent("brickback-show-residency-welcome", {
          detail: {
            summary: {
              bankId: "central-bank",
              accountId: "",
              ownerUuid: message.ownerUuid,
              balanceUnits: message.balanceUnits ?? packageUnits,
              residentialWelcomePackageGranted: message.residentialWelcomePackageGranted ?? true,
              residentialWelcomePackageUnits: packageUnits,
            },
          },
        }));
        return;
      }

      if (!shouldOpenDevelopmentAfterLogin(message)) {
        renderCanvas.focus();
        return;
      }

      void waitForFinanceWelcomeDecision().then((residencyWelcomeShown) => {
        if (!residencyWelcomeShown) {
          showDevelopmentWorkspace();
        }
      });
    }
  });

  if (new URLSearchParams(window.location.search).get("develop") === "quarter"
    && window.localStorage.getItem(AUTH_STORAGE_KEY) === "true") {
    showDevelopmentWorkspace();
  }

  scene.onBeforeRenderObservable.add(() => {
    if (!overlay.classList.contains("hidden") || !developmentWorkspace.classList.contains("hidden")) {
      prompt.classList.add("hidden");
      return;
    }

    let nearestDistance = Number.POSITIVE_INFINITY;
    constructionBarriers.forEach((barrier) => {
      nearestDistance = Math.min(nearestDistance, distanceToBarrier(camera.position, barrier));
    });

    const shouldShowPrompt = nearestDistance <= DEVELOPMENT_PROMPT_DISTANCE;
    prompt.classList.toggle("hidden", !shouldShowPrompt);

    if (shouldShowPrompt && document.pointerLockElement === renderCanvas) {
      document.exitPointerLock();
    }
  });
}

function isDevelopmentUiActive() {
  return Boolean(
    document.querySelector(".development-prompt:not(.hidden)") ||
    document.querySelector(".login-overlay:not(.hidden)") ||
    document.querySelector(".development-workspace:not(.hidden)") ||
    document.querySelector(".residency-welcome-overlay:not(.hidden)")
  );
}

function enablePointerLock() {
  scene.onPointerObservable.add((pointerInfo) => {
    if (pointerInfo.type === PointerEventTypes.POINTERDOWN) {
      if (handleDoorPick(pointerInfo.pickInfo?.pickedMesh) || triggerNearbyDoor()) {
        return;
      }
    }

    if (
      pointerInfo.type === PointerEventTypes.POINTERDOWN &&
      document.pointerLockElement !== renderCanvas &&
      !isDevelopmentUiActive()
    ) {
      renderCanvas.requestPointerLock();
    }
  });
}

function enableKeyboardTurning() {
  const pressed = new Set<string>();

  window.addEventListener("keydown", (event) => {
    if ((event.code === "KeyF" || event.code === "Enter") && triggerNearbyDoor()) {
      event.preventDefault();
      return;
    }

    pressed.add(event.code);
  });

  window.addEventListener("keyup", (event) => {
    pressed.delete(event.code);
  });

  scene.onBeforeRenderObservable.add(() => {
    if (pressed.has("KeyQ")) {
      camera.rotation.y -= KEYBOARD_TURN_SPEED;
    }

    if (pressed.has("KeyE")) {
      camera.rotation.y += KEYBOARD_TURN_SPEED;
    }
  });
}

function enableWalkingGait() {
  const pressed = new Set<string>();
  const movementCodes = new Set([
    "KeyW",
    "KeyA",
    "KeyS",
    "KeyD",
    "KeyX",
    "ArrowUp",
    "ArrowDown",
    "ArrowLeft",
    "ArrowRight",
  ]);
  let phase = 0;
  let appliedBob = 0;

  window.addEventListener("keydown", (event) => {
    pressed.add(event.code);
  });

  window.addEventListener("keyup", (event) => {
    pressed.delete(event.code);
  });

  scene.onBeforeRenderObservable.add(() => {
    const deltaSeconds = Math.min(engine.getDeltaTime() / 1000, 0.05);
    const walking = Array.from(movementCodes).some((code) => pressed.has(code));
    const forwardOrBack = pressed.has("KeyW") || pressed.has("ArrowUp") || pressed.has("KeyS") || pressed.has("KeyX") || pressed.has("ArrowDown");

    let targetBob = 0;
    if (walking) {
      phase += deltaSeconds * WALK_STEP_FREQUENCY * (forwardOrBack ? 1 : 0.82);
      camera.speed = WALK_BASE_SPEED;
      targetBob = Math.abs(Math.sin(phase)) * WALK_HEAD_BOB_HEIGHT;
    } else {
      camera.speed = WALK_BASE_SPEED;
    }

    const nextBob = appliedBob + (targetBob - appliedBob) * WALK_HEAD_BOB_SMOOTHING;
    camera.position.y += nextBob - appliedBob;
    appliedBob = nextBob;
  });
}

function showPerformanceLog() {
  let samples = 0;
  let totalFps = 0;

  scene.onBeforeRenderObservable.add(() => {
    if (samples >= 180) {
      return;
    }

    samples += 1;
    totalFps += engine.getFps();

    if (samples === 180) {
      const avg = Math.round(totalFps / samples);
      console.info(`Initial performance sample: ${avg} FPS, ${scene.getActiveMeshes().length} active meshes, ${houseMeshCount} house meshes.`);
    }
  });
}

addChunkBorders();
addHud();
addFinanceWidget();
addCottageDebugLegend();
addMetricsPanel();
addDevelopmentPrompt();
enablePointerLock();
enableKeyboardTurning();
enableWalkingGait();
showPerformanceLog();
scene.onBeforeCameraRenderObservable.add(() => {
  blockInteriorWallLeaks();
});

async function bootstrapWorld() {
  currentChunkIndex = Math.floor((camera.position.x + CHUNK_SIZE / 2) / CHUNK_SIZE);
  await refreshAvailableTiles(true);
  updateChunkWindow();
  camera.applyGravity = true;
}

void bootstrapWorld();

function recoverEscapedInteriorCamera() {
  if (worldMode !== "semidetachedInterior") {
    lastInteriorBoundsEvent = null;
    return;
  }

  const attemptedBoundsPosition = camera.position.clone();
  camera.position.x = Math.max(INTERIOR_PLAY_BOUNDS.minX, Math.min(INTERIOR_PLAY_BOUNDS.maxX, camera.position.x));
  camera.position.z = Math.max(INTERIOR_PLAY_BOUNDS.minZ, Math.min(INTERIOR_PLAY_BOUNDS.maxZ, camera.position.z));

  if (attemptedBoundsPosition.subtract(camera.position).lengthSquared() > 0.000001) {
    lastInteriorBoundsEvent = {
      attemptedPlan: vectorPlanEventPoint(attemptedBoundsPosition),
      resolvedPlan: vectorPlanEventPoint(camera.position),
    };
  }

  const escaped =
    camera.position.x < INTERIOR_ESCAPE_BOUNDS.minX ||
    camera.position.x > INTERIOR_ESCAPE_BOUNDS.maxX ||
    camera.position.y < INTERIOR_ESCAPE_BOUNDS.minY ||
    camera.position.y > INTERIOR_ESCAPE_BOUNDS.maxY ||
    camera.position.z < INTERIOR_ESCAPE_BOUNDS.minZ ||
    camera.position.z > INTERIOR_ESCAPE_BOUNDS.maxZ;

  if (!escaped) {
    return;
  }

  resetInteriorCamera();
  interiorFloorLevel = "ground";
  interiorStairAssistActive = false;
}

function roundEventNumber(value: number | undefined | null) {
  return typeof value === "number" && Number.isFinite(value) ? Number(value.toFixed(3)) : null;
}

function vectorEventPoint(point: Vector3) {
  return {
    x: roundEventNumber(point.x),
    y: roundEventNumber(point.y),
    z: roundEventNumber(point.z),
  };
}

function worldToPlanX(x: number) {
  return INTERIOR_PLAN_CENTER_X + (x - INTERIOR_PLAN_CENTER_X) / INTERIOR_PLAN_SCALE;
}

function worldToPlanZ(z: number) {
  return z / INTERIOR_PLAN_SCALE;
}

function vectorPlanEventPoint(point: Vector3) {
  return {
    x: roundEventNumber(worldToPlanX(point.x)),
    z: roundEventNumber(worldToPlanZ(point.z)),
  };
}

function getInteriorCameraPlanPoint() {
  return {
    x: worldToPlanX(camera.position.x),
    z: worldToPlanZ(camera.position.z),
  };
}

function distanceToPlanWallRect(point: InteriorPlanPoint, wall: (typeof INTERIOR_GROUND_WALL_DEFINITIONS)[number]) {
  const dx = Math.max(wall.xMin - point.x, 0, point.x - wall.xMax);
  const dz = Math.max(wall.zMin - point.z, 0, point.z - wall.zMax);
  return Math.hypot(dx, dz);
}

function getNearestInteriorWall(point = getInteriorCameraPlanPoint()) {
  return INTERIOR_GROUND_WALL_DEFINITIONS.reduce<{
    name: string;
    distance: number;
    xMin: number;
    xMax: number;
    zMin: number;
    zMax: number;
  } | null>((nearest, wall) => {
    const distance = distanceToPlanWallRect(point, wall);
    if (nearest && nearest.distance <= distance) {
      return nearest;
    }
    return {
      name: wall.name,
      distance,
      xMin: wall.xMin,
      xMax: wall.xMax,
      zMin: wall.zMin,
      zMax: wall.zMax,
    };
  }, null);
}

function blockInteriorWallLeaks() {
  if (worldMode !== "semidetachedInterior") {
    lastInteriorCameraPosition = null;
    lastInteriorSafeGroundPosition = null;
    return;
  }

  if (!lastInteriorCameraPosition) {
    lastInteriorCameraPosition = camera.position.clone();
    lastInteriorSafeGroundPosition = camera.position.clone();
    return;
  }

  const previous = lastInteriorCameraPosition;
  const attempted = camera.position.clone();
  const radius = INTERIOR_GROUND_WALL_GUARD_RADIUS;
  const shouldApplyGroundWallCollision =
    interiorFloorLevel === "ground" ||
    camera.position.y < INTERIOR_UPPER_EYE_HEIGHT - 0.45 ||
    previous.y < INTERIOR_UPPER_EYE_HEIGHT - 0.45 ||
    camera.position.z >= scaleInteriorZ(1.44) ||
    previous.z >= scaleInteriorZ(1.44);

  if (shouldApplyGroundWallCollision) {
    const resolved = resolveInteriorGroundWallCollision(camera.position, previous, radius);
    camera.position.x = resolved.position.x;
    camera.position.z = resolved.position.z;

    if (resolved.pushed) {
      interiorStairAssistActive = false;
      lastInteriorWallGuardEvent = {
        kind: "resolved-wall",
        floor: interiorFloorLevel,
        wallName: resolved.wallName,
        previous: vectorEventPoint(previous),
        attempted: vectorEventPoint(attempted),
        resolved: vectorEventPoint(camera.position),
        previousPlan: vectorPlanEventPoint(previous),
        attemptedPlan: vectorPlanEventPoint(attempted),
        resolvedPlan: vectorPlanEventPoint(camera.position),
      };
    }
  }

  if (shouldApplyGroundWallCollision) {
    lastInteriorSafeGroundPosition = camera.position.clone();
  }

  lastInteriorCameraPosition = camera.position.clone();
}

function applyInteriorStairAssist() {
  if (worldMode !== "semidetachedInterior") {
    return;
  }

  camera.applyGravity = false;

  const onStairs =
    camera.position.x >= INTERIOR_STAIR.minX &&
    camera.position.x <= INTERIOR_STAIR.maxX &&
    camera.position.z >= INTERIOR_STAIR.bottomZ &&
    camera.position.z <= INTERIOR_STAIR.topZ;

  let targetY = interiorFloorLevel === "upper" ? INTERIOR_UPPER_EYE_HEIGHT : INTERIOR_EYE_HEIGHT;

  if (onStairs) {
    const progress = Math.max(
      0,
      Math.min(1, (camera.position.z - INTERIOR_STAIR.bottomZ) / (INTERIOR_STAIR.topZ - INTERIOR_STAIR.bottomZ))
    );

    if (!interiorStairAssistActive) {
      interiorStairAssistActive =
        (interiorFloorLevel === "ground" && progress < 0.24) ||
        (interiorFloorLevel === "upper" && progress > 0.76);
    }

    if (interiorStairAssistActive) {
      targetY = INTERIOR_EYE_HEIGHT + progress * INTERIOR_UPPER_FLOOR_Y;

      if (progress > 0.86) {
        interiorFloorLevel = "upper";
      } else if (progress < 0.14) {
        interiorFloorLevel = "ground";
      }
    }
  } else {
    interiorStairAssistActive = false;
  }

  camera.position.y += (targetY - camera.position.y) * 0.42;
}

engine.runRenderLoop(() => {
  const now = performance.now();
  if (worldMode === "street" && now - lastWorldUpdate >= WORLD_UPDATE_INTERVAL_MS) {
    updateChunkWindow();
    lastWorldUpdate = now;
  }
  blockInteriorWallLeaks();
  applyInteriorStairAssist();
  recoverEscapedInteriorCamera();
  scene.render();
});

window.addEventListener("resize", () => {
  engine.resize();
});
