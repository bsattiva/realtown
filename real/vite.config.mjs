import { defineConfig } from "vite";

function unityCompressedHeaders() {
  return {
    name: "unity-compressed-headers",
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        applyUnityHeaders(req.url, res);
        next();
      });
    },
    configurePreviewServer(server) {
      server.middlewares.use((req, res, next) => {
        applyUnityHeaders(req.url, res);
        next();
      });
    },
  };
}

function applyUnityHeaders(url, res) {
  if (!url?.startsWith("/unity-interior/Build/") || !url.endsWith(".gz")) {
    return;
  }

  res.setHeader("Content-Encoding", "gzip");

  if (url.endsWith(".wasm.gz")) {
    res.setHeader("Content-Type", "application/wasm");
  } else if (url.endsWith(".js.gz")) {
    res.setHeader("Content-Type", "application/javascript");
  } else if (url.endsWith(".data.gz")) {
    res.setHeader("Content-Type", "application/octet-stream");
  }
}

export default defineConfig({
  server: {
    proxy: {
      "/real_tiles": "http://localhost:8090",
    },
  },
  preview: {
    proxy: {
      "/real_tiles": "http://localhost:8090",
    },
  },
  plugins: [unityCompressedHeaders()],
});
