import assert from "node:assert/strict";
import { spawn, spawnSync } from "node:child_process";
import { randomBytes } from "node:crypto";
import { mkdir, readdir, unlink, writeFile } from "node:fs/promises";
import { createConnection } from "node:net";
import { dirname, resolve } from "node:path";
import { request } from "node:http";
import { setTimeout as delay } from "node:timers/promises";
import { fileURLToPath } from "node:url";

const chromePath = process.env.CHROME_PATH || "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe";
const port = Number(process.env.REAL_STREET_WALK_TEST_PORT || 6100 + Math.floor(Math.random() * 500));
const debugPort = Number(process.env.REAL_STREET_WALK_DEBUG_PORT || 7200 + Math.floor(Math.random() * 500));
const appUrlArgument = process.argv.find((arg) => arg.startsWith("--app-url="))?.slice("--app-url=".length);
const providedAppUrl = appUrlArgument || process.env.REAL_STREET_WALK_APP_URL;
const appUrl = providedAppUrl
  ? `${providedAppUrl}${providedAppUrl.includes("?") ? "&" : "?"}realWalkSmoke=street&cacheBust=${Date.now()}`
  : `http://localhost:${port}/?realWalkSmoke=street&cacheBust=${Date.now()}`;
const projectRoot = dirname(dirname(fileURLToPath(import.meta.url)));
const artifactDir = resolve(projectRoot, "test-artifacts", "street-walk");
const processes = [];

function startProcess(command, args, options = {}) {
  const child = spawn(command, args, {
    stdio: ["ignore", "pipe", "pipe"],
    windowsHide: true,
    ...options,
  });
  processes.push(child);
  return child;
}

async function waitForHttp(url, timeoutMs) {
  const started = Date.now();
  while (Date.now() - started < timeoutMs) {
    try {
      const status = await new Promise((resolve, reject) => {
        const req = request(url, (res) => {
          res.resume();
          resolve(res.statusCode ?? 0);
        });
        req.on("error", reject);
        req.setTimeout(1000, () => req.destroy(new Error("HTTP probe timed out.")));
        req.end();
      });

      if (status > 0 && status < 500) {
        return;
      }
    } catch {
      await delay(300);
    }
  }
  throw new Error(`Timed out waiting for ${url}`);
}

async function fetchJson(url, timeoutMs) {
  const started = Date.now();

  while (Date.now() - started < timeoutMs) {
    try {
      const response = await fetch(url);
      if (response.ok) {
        return await response.json();
      }
    } catch {
      await delay(250);
    }
  }

  throw new Error(`Timed out waiting for JSON from ${url}`);
}

async function createCdpClient(webSocketUrl) {
  const socket = await connectWebSocket(webSocketUrl);
  let nextId = 1;
  const pending = new Map();
  const waiters = new Map();

  socket.onMessage((data) => {
    const message = JSON.parse(data);

    if (message.id && pending.has(message.id)) {
      const { resolve, reject } = pending.get(message.id);
      pending.delete(message.id);
      if (message.error) {
        reject(new Error(`${message.error.message}: ${message.error.data ?? ""}`));
      } else {
        resolve(message.result);
      }
      return;
    }

    if (message.method && waiters.has(message.method)) {
      const resolvers = waiters.get(message.method);
      waiters.delete(message.method);
      resolvers.forEach((resolve) => resolve(message.params));
    }
  });

  function send(method, params = {}) {
    const id = nextId;
    nextId += 1;
    socket.send(JSON.stringify({ id, method, params }));
    return new Promise((resolve, reject) => {
      pending.set(id, { resolve, reject });
    });
  }

  function waitForEvent(method, timeoutMs) {
    return new Promise((resolve, reject) => {
      const timeout = setTimeout(() => {
        const resolvers = waiters.get(method)?.filter((item) => item !== resolve);
        if (resolvers?.length) {
          waiters.set(method, resolvers);
        } else {
          waiters.delete(method);
        }
        reject(new Error(`Timed out waiting for ${method}`));
      }, timeoutMs);

      const wrappedResolve = (params) => {
        clearTimeout(timeout);
        resolve(params);
      };

      const resolvers = waiters.get(method) ?? [];
      resolvers.push(wrappedResolve);
      waiters.set(method, resolvers);
    });
  }

  return {
    send,
    waitForEvent,
    close: () => socket.close(),
  };
}

async function connectWebSocket(webSocketUrl) {
  const url = new URL(webSocketUrl);
  const key = randomBytes(16).toString("base64");
  const socket = createConnection(Number(url.port), url.hostname);
  const messageHandlers = [];
  let buffer = Buffer.alloc(0);
  let handshakeComplete = false;
  let handshakeBuffer = Buffer.alloc(0);

  await new Promise((resolve, reject) => {
    socket.once("error", reject);
    socket.once("connect", () => {
      socket.write([
        `GET ${url.pathname}${url.search} HTTP/1.1`,
        `Host: ${url.host}`,
        "Upgrade: websocket",
        "Connection: Upgrade",
        `Sec-WebSocket-Key: ${key}`,
        "Sec-WebSocket-Version: 13",
        "",
        "",
      ].join("\r\n"));
    });

    const onData = (chunk) => {
      handshakeBuffer = Buffer.concat([handshakeBuffer, chunk]);
      const marker = handshakeBuffer.indexOf("\r\n\r\n");
      if (marker === -1) {
        return;
      }

      const header = handshakeBuffer.slice(0, marker).toString("utf8");
      if (!header.includes(" 101 ")) {
        reject(new Error(`WebSocket handshake failed:\n${header}`));
        return;
      }

      handshakeComplete = true;
      socket.off("data", onData);
      const rest = handshakeBuffer.slice(marker + 4);
      if (rest.length > 0) {
        handleFrameData(rest);
      }
      resolve();
    };

    socket.on("data", onData);
  });

  socket.on("data", (chunk) => {
    if (handshakeComplete) {
      handleFrameData(chunk);
    }
  });

  function handleFrameData(chunk) {
    buffer = Buffer.concat([buffer, chunk]);

    while (buffer.length >= 2) {
      const first = buffer[0];
      const second = buffer[1];
      const opcode = first & 0x0f;
      let length = second & 0x7f;
      let offset = 2;

      if (length === 126) {
        if (buffer.length < offset + 2) {
          return;
        }
        length = buffer.readUInt16BE(offset);
        offset += 2;
      } else if (length === 127) {
        if (buffer.length < offset + 8) {
          return;
        }
        const high = buffer.readUInt32BE(offset);
        const low = buffer.readUInt32BE(offset + 4);
        length = high * 2 ** 32 + low;
        offset += 8;
      }

      const masked = Boolean(second & 0x80);
      const maskLength = masked ? 4 : 0;
      if (buffer.length < offset + maskLength + length) {
        return;
      }

      let payload = buffer.slice(offset + maskLength, offset + maskLength + length);
      if (masked) {
        const mask = buffer.slice(offset, offset + 4);
        payload = Buffer.from(payload.map((byte, index) => byte ^ mask[index % 4]));
      }

      buffer = buffer.slice(offset + maskLength + length);

      if (opcode === 1) {
        const text = payload.toString("utf8");
        messageHandlers.forEach((handler) => handler(text));
      } else if (opcode === 8) {
        socket.end();
      }
    }
  }

  function send(text) {
    const payload = Buffer.from(text, "utf8");
    const mask = randomBytes(4);
    let header;

    if (payload.length < 126) {
      header = Buffer.from([0x81, 0x80 | payload.length]);
    } else if (payload.length < 65536) {
      header = Buffer.alloc(4);
      header[0] = 0x81;
      header[1] = 0x80 | 126;
      header.writeUInt16BE(payload.length, 2);
    } else {
      header = Buffer.alloc(10);
      header[0] = 0x81;
      header[1] = 0x80 | 127;
      header.writeUInt32BE(0, 2);
      header.writeUInt32BE(payload.length, 6);
    }

    const maskedPayload = Buffer.from(payload.map((byte, index) => byte ^ mask[index % 4]));
    socket.write(Buffer.concat([header, mask, maskedPayload]));
  }

  return {
    send,
    onMessage: (handler) => messageHandlers.push(handler),
    close: () => socket.end(),
  };
}

async function evaluate(cdp, expression) {
  const result = await cdp.send("Runtime.evaluate", {
    expression,
    returnByValue: true,
    awaitPromise: false,
  });

  if (result.exceptionDetails) {
    throw new Error(result.exceptionDetails.text ?? "Runtime.evaluate failed.");
  }

  return result.result.value;
}

async function waitForWalkPayload(cdp, timeoutMs) {
  const started = Date.now();
  let diagnostics = null;

  while (Date.now() - started < timeoutMs) {
    const text = await evaluate(
      cdp,
      `(() => document.querySelector("#real-walk-smoke")?.textContent ?? null)()`
    );

    if (text) {
      const payload = JSON.parse(text);
      if (payload.status !== "running") {
        return payload;
      }
    }

    diagnostics = await evaluate(
      cdp,
      `(() => ({
        url: location.href,
        hasHarnessElement: Boolean(document.querySelector("#real-walk-smoke")),
        harnessText: document.querySelector("#real-walk-smoke")?.textContent ?? null,
        metrics: document.querySelector(".metrics")?.textContent ?? null,
        bodyTail: document.body.innerText.slice(-1000)
      }))()`
    );
    await delay(1000);
  }

  throw new Error(`Street walk result was not found in DOM.\n${JSON.stringify(diagnostics, null, 2)}`);
}

async function saveStageImages(payload) {
  await mkdir(artifactDir, { recursive: true });
  const existingFiles = await readdir(artifactDir).catch(() => []);
  await Promise.all(
    existingFiles
      .filter((filename) => filename.endsWith(".png"))
      .map((filename) => unlink(resolve(artifactDir, filename)))
  );
  const trace = payload.trace ?? payload;
  const stages = trace.stages ?? [];
  const manifest = {
    ...payload,
    trace: {
      ...trace,
      stages: stages.map((stage, index) => {
        const filename = `${String(index + 1).padStart(2, "0")}-${stage.label}.png`;
        return {
          label: stage.label,
          file: filename,
          state: stage.state,
        };
      }),
    },
    stages: stages.map((stage, index) => {
      const filename = `${String(index + 1).padStart(2, "0")}-${stage.label}.png`;
      return {
        label: stage.label,
        file: filename,
        state: stage.state,
      };
    }),
  };

  for (const [index, stage] of stages.entries()) {
    const base64 = stage.image?.replace(/^data:image\/png;base64,/, "");
    if (!base64) {
      continue;
    }
    const filename = `${String(index + 1).padStart(2, "0")}-${stage.label}.png`;
    await writeFile(resolve(artifactDir, filename), Buffer.from(base64, "base64"));
  }

  await writeFile(resolve(artifactDir, "manifest.json"), JSON.stringify(manifest, null, 2));
  return manifest;
}

function assertStageHasVisualContext(manifest, label) {
  const stage = manifest.trace?.stages?.find((item) => item.label === label);
  assert.ok(stage, `Missing screenshot stage "${label}". See ${resolve(artifactDir, "manifest.json")}`);

  const sample = stage.state?.canvasSample;
  assert.ok(sample, `Screenshot stage "${label}" has no canvas sample. See ${resolve(artifactDir, "manifest.json")}`);
  assert.ok(
    sample.channelRange > 12 || sample.uniqueBuckets > 8,
    `Screenshot stage "${label}" is visually featureless, so it is not credible evidence. See ${resolve(
      artifactDir,
      stage.file
    )}`
  );
}

try {
  if (!providedAppUrl) {
    const vite = startProcess("npm", ["run", "preview", "--", "--host", "127.0.0.1", "--port", String(port), "--strictPort"], {
      cwd: projectRoot,
      shell: true,
    });
    vite.stderr.on("data", (chunk) => process.stderr.write(chunk));
  }

  await waitForHttp(appUrl, 30000);

  const chrome = startProcess(chromePath, [
    "--headless=new",
    "--disable-gpu",
    "--no-first-run",
    "--no-default-browser-check",
    `--remote-debugging-port=${debugPort}`,
    "about:blank",
  ]);
  chrome.stderr.on("data", (chunk) => process.stderr.write(chunk));

  await fetchJson(`http://127.0.0.1:${debugPort}/json/version`, 30000);
  const targets = await fetchJson(`http://127.0.0.1:${debugPort}/json/list`, 30000);
  const pageTarget = targets.find((target) => target.type === "page" && target.webSocketDebuggerUrl);
  assert.ok(pageTarget, `No Chrome page target was available.\n${JSON.stringify(targets, null, 2)}`);
  const cdp = await createCdpClient(pageTarget.webSocketDebuggerUrl);
  await cdp.send("Page.enable");
  await cdp.send("Runtime.enable");
  await cdp.send("Page.navigate", { url: appUrl });
  await cdp.waitForEvent("Page.loadEventFired", 30000);
  const payload = await waitForWalkPayload(cdp, 180000);
  cdp.close();

  const manifest = await saveStageImages(payload);
  const failures = payload.trace?.failures ?? [];
  assert.equal(payload.status, "done", `Walk harness wrapper failed. See ${resolve(artifactDir, "manifest.json")}`);
  assert.equal(
    payload.trace?.status,
    "done",
    `Street-to-apartment walk failed: ${failures.join("; ") || "unknown failure"}. See ${resolve(artifactDir, "manifest.json")}`
  );
  assert.equal(
    payload.trace?.crossedKitchenWall,
    false,
    `Kitchen wall was crossed. See ${resolve(artifactDir, "manifest.json")}`
  );
  assertStageHasVisualContext(manifest, "street");
  assertStageHasVisualContext(manifest, "lobby");
  console.log(JSON.stringify(manifest, null, 2));
} finally {
  for (const child of processes.reverse()) {
    if (!child.killed) {
      if (process.platform === "win32") {
        spawnSync("taskkill", ["/pid", String(child.pid), "/T", "/F"], { stdio: "ignore" });
      } else {
        child.kill();
      }
    }
  }
}
