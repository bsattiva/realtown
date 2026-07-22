import assert from "node:assert/strict";
import { spawn, spawnSync } from "node:child_process";
import { dirname } from "node:path";
import { request } from "node:http";
import { setTimeout as delay } from "node:timers/promises";
import { fileURLToPath } from "node:url";

const chromePath = process.env.CHROME_PATH || "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe";
const port = Number(process.env.REAL_WALK_TEST_PORT || 5600 + Math.floor(Math.random() * 500));
const appUrl = `http://localhost:${port}/?realWalkSmoke=1`;
const projectRoot = dirname(dirname(fileURLToPath(import.meta.url)));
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

async function collectProcessOutput(child) {
  let stdout = "";
  let stderr = "";
  child.stdout.on("data", (chunk) => {
    stdout += chunk.toString();
  });
  child.stderr.on("data", (chunk) => {
    stderr += chunk.toString();
  });

  const exitCode = await new Promise((resolve) => {
    child.on("exit", resolve);
  });

  return { exitCode, stdout, stderr };
}

function decodeHtml(text) {
  return text
    .replace(/&quot;/g, "\"")
    .replace(/&#39;/g, "'")
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">");
}

try {
  const vite = startProcess("npm", ["run", "dev", "--", "--host", "127.0.0.1", "--port", String(port), "--strictPort"], {
    cwd: projectRoot,
    shell: true,
  });
  vite.stderr.on("data", (chunk) => process.stderr.write(chunk));

  await waitForHttp(appUrl, 30000);

  let match = null;
  let payload = null;
  let lastStdout = "";
  let lastStderr = "";
  const started = Date.now();

  while (!payload && Date.now() - started < 120000) {
    const chrome = startProcess(chromePath, [
      "--headless=new",
      "--disable-gpu",
      "--no-first-run",
      "--no-default-browser-check",
      "--virtual-time-budget=90000",
      "--dump-dom",
      appUrl,
    ]);
    const { exitCode, stdout, stderr } = await collectProcessOutput(chrome);

    assert.equal(exitCode, 0, `Chrome exited with ${exitCode}: ${stderr}`);
    lastStdout = stdout;
    lastStderr = stderr;
    match = stdout.match(/<pre id="real-walk-smoke">([^<]*)<\/pre>/);

    if (match) {
      const candidate = JSON.parse(decodeHtml(match[1]));
      if (candidate.status !== "running") {
        payload = candidate;
      }
    }

    if (!payload) {
      match = null;
      await delay(1000);
    }
  }

  assert.ok(payload, `Runtime walk result was not found in DOM.\n${lastStderr}\n${lastStdout.slice(-2000)}`);

  console.log(JSON.stringify(payload, null, 2));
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
