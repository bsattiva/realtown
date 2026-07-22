# Deployment Requirements

## Goal

Prepare the project so it can be deployed easily later, preferably to a fresh VPS, without relying on fragile manual steps.

The current VPS is memory-tight, so deployment is parked for now. These requirements capture what should be changed in the project so deployment is boring when a better host is available.

## Build Requirements

- Provide one production build command from the repository root, for example `npm run build:web`.
- The build command should build the Vite/Babylon app under `real`.
- The final deployable artifact should be `real/dist`.
- Unity WebGL should continue to be built locally from the Unity editor for now using `Real World -> Build WebGL To App`.
- Do not require Node, Unity, or build tooling on the VPS.

## Unity WebGL Wrapper Patch

Unity regenerates these files during WebGL builds:

- `real/public/unity-interior/index.html`
- `real/public/unity-interior/TemplateData/style.css`

The project should include an automated patch step, for example:

- `real/scripts/patch-unity-webgl.mjs`
- `npm run patch:unity`

The patch must restore:

- Fullscreen Unity canvas.
- Hidden Unity footer.
- Fixed fullscreen container.
- Correct canvas sizing for desktop and mobile.

The production build command should run the Unity wrapper patch before building the Vite app.

## Static Hosting Requirements

The deployed app is static:

- Vite app files from `real/dist`.
- Unity WebGL files copied into `real/dist/unity-interior`.

The server must support SPA fallback:

- Unknown routes should fall back to `index.html`.

The server must serve Unity compressed files with correct headers:

- `.wasm.gz` with `Content-Encoding: gzip` and `application/wasm`.
- `.js.gz` with `Content-Encoding: gzip` and `application/javascript`.
- `.data.gz` with `Content-Encoding: gzip` and `application/octet-stream`.

## Docker Runtime

Dockerizing the runtime is desirable.

The Docker image should contain:

- nginx.
- Built Vite files.
- Unity WebGL files.
- Correct nginx headers for Unity `.gz` assets.
- SPA fallback config.

Suggested files:

- `Dockerfile`
- `docker/nginx.conf`
- `.dockerignore`
- `deploy/docker-compose.yml`

Expected flow:

```text
Build Unity locally in the editor
        ↓
Patch Unity WebGL wrapper
        ↓
Build Vite app into real/dist
        ↓
Build Docker image containing real/dist
        ↓
Run image on VPS with Docker Compose
```

Example runtime Dockerfile shape:

```dockerfile
FROM nginx:alpine
COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY real/dist /usr/share/nginx/html
```

## Not In Scope For Now

- Do not dockerize the Unity build process yet.
- Do not run Unity builds on the VPS.
- Do not rely on the VPS to run `npm run build`.
- Do not introduce a Node production server for this static app.

Unity-in-Docker is possible, but it is heavy, licensing-sensitive, slower, and unnecessary while Unity is still being iterated manually in the editor.

## Deploy Scripts

Add example scripts even before deployment is active:

- `deploy/deploy.example.ps1`
- `deploy/deploy.example.sh`

The scripts should document the future flow:

```bash
npm run build:web
rsync -avz --delete real/dist/ user@server:/var/www/real-world/
```

or the Docker flow:

```bash
npm run build:web
docker build -t real-world .
docker compose up -d
```

## Smoke Checks

Add a production asset smoke check that verifies:

- `real/dist/index.html` exists.
- Unity WebGL build files exist under `real/dist/unity-interior/Build`.
- `unity-interior.wasm.gz` exists.
- `unity-interior.data.gz` exists.
- `unity-interior.framework.js.gz` exists.
- The Unity `index.html` fullscreen patch is present.
- The Unity CSS fullscreen patch is present.

This should prevent deploying a build where Unity reset the wrapper files.

## Recommended Future VPS

For a smooth first deployment, prefer:

- At least 2 GB RAM.
- nginx or Docker support.
- Enough disk for static assets and Docker images.
- SSH access.
- A subdomain for this app, not a path under an existing site.

Use a subdomain such as `real.example.com` because Unity WebGL and SPA routing are simpler that way.
