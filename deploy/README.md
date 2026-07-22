# Deployment Templates

These files are examples for a future VPS deployment. Edit the target host/path before using them.

## Static Upload

Build locally and upload the static files:

```powershell
.\deploy\deploy.example.ps1 -Target "user@example.com:/var/www/real-world/"
```

```bash
./deploy/deploy.example.sh user@example.com:/var/www/real-world/
```

This copies `real/dist` to the server. The server should use an nginx config equivalent to `docker/nginx.conf` so Unity WebGL `.gz` files get the correct headers and `/real_tiles` proxies to the realback API.

## Docker Runtime

Build the web app locally, then package it into nginx:

```powershell
.\deploy\deploy.example.ps1 -Docker
```

```bash
./deploy/deploy.example.sh user@example.com:/var/www/real-world/ docker
```

On the server, use `deploy/docker-compose.yml` as the starting point. It runs Postgres, realback, and the nginx web container together. The local example exposes the web app on port `18080`; change the published port on the `real-world` service for a VPS.
