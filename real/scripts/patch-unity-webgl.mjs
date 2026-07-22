import { readFile, writeFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";

const scriptDir = path.dirname(fileURLToPath(import.meta.url));
const unityRoot = path.resolve(scriptDir, "../public/unity-interior");
const indexPath = path.join(unityRoot, "index.html");
const stylePath = path.join(unityRoot, "TemplateData/style.css");

async function patchIndex() {
  let html = await readFile(indexPath, "utf8");
  const original = html;

  html = html.replace(
    /<canvas id="unity-canvas"[^>]*tabindex="-1"><\/canvas>/,
    '<canvas id="unity-canvas" tabindex="0"></canvas>',
  );
  html = html.replace(
    /<canvas id="unity-canvas"[^>]*tabindex="0"><\/canvas>/,
    '<canvas id="unity-canvas" tabindex="0"></canvas>',
  );

  html = html.replace(
    /canvas\.style\.width\s*=\s*"[^"]+";/,
    'canvas.style.width = "100vw";',
  );
  html = html.replace(
    /canvas\.style\.height\s*=\s*"[^"]+";/,
    'canvas.style.height = "100vh";',
  );

  html = html.replace(
    /var buildUrl = "Build";(?:\s*var unityBuildStamp = String\(Date\.now\(\)\);\s*var unityCacheBust = "\?v=" \+ encodeURIComponent\(unityBuildStamp\);)?/,
    'var buildUrl = "Build";\n      var unityBuildStamp = String(Date.now());\n      var unityCacheBust = "?v=" + encodeURIComponent(unityBuildStamp);',
  );
  html = html.replace(
    /var loaderUrl = buildUrl \+ "\/unity-interior\.loader\.js"(?: \+ unityCacheBust)?;/,
    'var loaderUrl = buildUrl + "/unity-interior.loader.js" + unityCacheBust;',
  );
  html = html.replace(
    /dataUrl: buildUrl \+ "\/unity-interior\.data\.gz"(?: \+ unityCacheBust)?/,
    'dataUrl: buildUrl + "/unity-interior.data.gz" + unityCacheBust',
  );
  html = html.replace(
    /frameworkUrl: buildUrl \+ "\/unity-interior\.framework\.js\.gz"(?: \+ unityCacheBust)?/,
    'frameworkUrl: buildUrl + "/unity-interior.framework.js.gz" + unityCacheBust',
  );
  html = html.replace(
    /codeUrl: buildUrl \+ "\/unity-interior\.wasm\.gz"(?: \+ unityCacheBust)?/,
    'codeUrl: buildUrl + "/unity-interior.wasm.gz" + unityCacheBust',
  );

  if (!html.includes("function focusUnityCanvas")) {
    html = html.replace(
      '      var canvas = document.querySelector("#unity-canvas");',
      `      var canvas = document.querySelector("#unity-canvas");
      var unityControlKeys = new Set(["w", "a", "s", "d", "q", "e", "arrowup", "arrowdown", "arrowleft", "arrowright"]);

      function focusUnityCanvas(lockPointer) {
        if (!canvas) {
          return;
        }
        canvas.focus({ preventScroll: true });
        if (lockPointer && document.pointerLockElement !== canvas && canvas.requestPointerLock) {
          canvas.requestPointerLock();
        }
      }

      ["pointerdown", "mousedown", "click"].forEach(function(eventName) {
        canvas.addEventListener(eventName, function() {
          focusUnityCanvas(true);
        });
      });

      window.addEventListener("keydown", function(event) {
        if (unityControlKeys.has(event.key.toLowerCase())) {
          focusUnityCanvas(false);
          event.preventDefault();
        }
      }, { capture: true });`,
    );
  }

  if (html !== original) {
    await writeFile(indexPath, html);
  }
}

async function patchStyle() {
  let css = await readFile(stylePath, "utf8");
  const original = css;

  css = css.replace(
    /^body \{ padding: 0; margin: 0 \}/m,
    "html, body { width: 100%; height: 100%; overflow: hidden; padding: 0; margin: 0; background: #111719 }",
  );
  css = css.replace(
    /^#unity-container \{ position: absolute \}/m,
    "#unity-container { position: fixed; inset: 0; width: 100%; height: 100% }",
  );
  css = css.replace(
    /^#unity-container\.unity-desktop \{ left: 50%; top: 50%; transform: translate\(-50%, -50%\) \}/m,
    "#unity-container.unity-desktop { left: 0; top: 0; transform: none }",
  );
  css = css.replace(
    /^#unity-canvas \{ background: #1F1F20 \}/m,
    "#unity-canvas { display: block; width: 100%; height: 100%; background: #1F1F20 }",
  );
  css = css.replace(
    /^#unity-footer \{ position: relative \}/m,
    "#unity-footer { display: none }",
  );

  if (!css.includes("#unity-footer { display: none }")) {
    css = css.replace(/^#unity-footer \{.*\}$/m, "#unity-footer { display: none }");
  }

  if (css !== original) {
    await writeFile(stylePath, css);
  }
}

await patchIndex();
await patchStyle();

console.log("Unity WebGL wrapper patched for fullscreen app hosting.");
