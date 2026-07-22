import assert from "node:assert/strict";
import { spawn, spawnSync } from "node:child_process";
import { dirname } from "node:path";
import { request } from "node:http";
import { setTimeout as delay } from "node:timers/promises";
import { fileURLToPath } from "node:url";

const chromePath = process.env.CHROME_PATH || "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe";
const port = Number(process.env.REAL_ENTRY_TEST_PORT || 5400 + Math.floor(Math.random() * 800));
const appUrl = `http://127.0.0.1:${port}/?realEntrySmoke=1`;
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
        req.setTimeout(1000, () => {
          req.destroy(new Error("HTTP probe timed out."));
        });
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

  while (!payload && Date.now() - started < 60000) {
    const chrome = startProcess(chromePath, [
      "--headless=new",
      "--disable-gpu",
      "--no-first-run",
      "--no-default-browser-check",
      "--virtual-time-budget=30000",
      "--dump-dom",
      appUrl,
    ]);
    const { exitCode, stdout, stderr } = await collectProcessOutput(chrome);

    assert.equal(exitCode, 0, `Chrome exited with ${exitCode}: ${stderr}`);
    lastStdout = stdout;
    lastStderr = stderr;
    match = stdout.match(/<pre id="real-entry-smoke">([^<]*)<\/pre>/);
    if (match) {
      const candidate = JSON.parse(match[1].replace(/&quot;/g, "\"").replace(/&amp;/g, "&"));
      if (candidate.status !== "running") {
        payload = candidate;
        break;
      }
    }

    await delay(1000);
  }

  assert.ok(payload, `Interior smoke result did not finish.\n${lastStderr}\n${lastStdout.slice(-2000)}`);
  assert.equal(payload.status, "pass", JSON.stringify(payload, null, 2));

  console.log("Interior entry smoke test passed.");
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
