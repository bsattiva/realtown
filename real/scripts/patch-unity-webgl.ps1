$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$unityRoot = Resolve-Path (Join-Path $scriptDir "..\public\unity-interior")
$indexPath = Join-Path $unityRoot "index.html"
$stylePath = Join-Path $unityRoot "TemplateData\style.css"

$html = Get-Content -Raw -LiteralPath $indexPath
$html = [regex]::Replace(
    $html,
    '<canvas id="unity-canvas"[^>]*tabindex="-1"></canvas>',
    '<canvas id="unity-canvas" tabindex="0"></canvas>'
)
$html = [regex]::Replace(
    $html,
    '<canvas id="unity-canvas"[^>]*tabindex="0"></canvas>',
    '<canvas id="unity-canvas" tabindex="0"></canvas>'
)
$html = [regex]::Replace($html, 'canvas\.style\.width\s*=\s*"[^"]+";', 'canvas.style.width = "100vw";')
$html = [regex]::Replace($html, 'canvas\.style\.height\s*=\s*"[^"]+";', 'canvas.style.height = "100vh";')
$html = [regex]::Replace(
    $html,
    'var buildUrl = "Build";(?:\s*var unityBuildStamp = String\(Date\.now\(\)\);\s*var unityCacheBust = "\?v=" \+ encodeURIComponent\(unityBuildStamp\);)?',
    "var buildUrl = `"Build`";`n      var unityBuildStamp = String(Date.now());`n      var unityCacheBust = `"?v=`" + encodeURIComponent(unityBuildStamp);"
)
$html = [regex]::Replace(
    $html,
    'var loaderUrl = buildUrl \+ "/unity-interior\.loader\.js"(?: \+ unityCacheBust)?;',
    'var loaderUrl = buildUrl + "/unity-interior.loader.js" + unityCacheBust;'
)
$html = [regex]::Replace(
    $html,
    'dataUrl: buildUrl \+ "/unity-interior\.data\.gz"(?: \+ unityCacheBust)?',
    'dataUrl: buildUrl + "/unity-interior.data.gz" + unityCacheBust'
)
$html = [regex]::Replace(
    $html,
    'frameworkUrl: buildUrl \+ "/unity-interior\.framework\.js\.gz"(?: \+ unityCacheBust)?',
    'frameworkUrl: buildUrl + "/unity-interior.framework.js.gz" + unityCacheBust'
)
$html = [regex]::Replace(
    $html,
    'codeUrl: buildUrl \+ "/unity-interior\.wasm\.gz"(?: \+ unityCacheBust)?',
    'codeUrl: buildUrl + "/unity-interior.wasm.gz" + unityCacheBust'
)
if (-not $html.Contains("function focusUnityCanvas")) {
    $focusScript = @'
      var canvas = document.querySelector("#unity-canvas");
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
      }, { capture: true });
'@
    $html = $html.Replace('      var canvas = document.querySelector("#unity-canvas");', $focusScript)
}
Set-Content -LiteralPath $indexPath -Value $html -NoNewline

$css = Get-Content -Raw -LiteralPath $stylePath
$css = [regex]::Replace(
    $css,
    '(?m)^body \{ padding: 0; margin: 0 \}',
    'html, body { width: 100%; height: 100%; overflow: hidden; padding: 0; margin: 0; background: #111719 }'
)
$css = [regex]::Replace(
    $css,
    '(?m)^#unity-container \{ position: absolute \}',
    '#unity-container { position: fixed; inset: 0; width: 100%; height: 100% }'
)
$css = [regex]::Replace(
    $css,
    '(?m)^#unity-container\.unity-desktop \{ left: 50%; top: 50%; transform: translate\(-50%, -50%\) \}',
    '#unity-container.unity-desktop { left: 0; top: 0; transform: none }'
)
$css = [regex]::Replace(
    $css,
    '(?m)^#unity-canvas \{ background: #1F1F20 \}',
    '#unity-canvas { display: block; width: 100%; height: 100%; background: #1F1F20 }'
)
$css = [regex]::Replace($css, '(?m)^#unity-footer \{ position: relative \}', '#unity-footer { display: none }')
$css = [regex]::Replace($css, '(?m)^#unity-footer \{(?! display: none \}).*\}', '#unity-footer { display: none }')
Set-Content -LiteralPath $stylePath -Value $css -NoNewline

Write-Host "Unity WebGL wrapper patched for fullscreen app hosting."
