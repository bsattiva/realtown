$ErrorActionPreference = "Stop"

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
$failures = New-Object System.Collections.Generic.List[string]
$pending = New-Object System.Collections.Generic.List[string]

function Test-Requirement {
    param(
        [string] $Name,
        [scriptblock] $Check
    )

    try {
        $result = & $Check
        if ($result) {
            Write-Host "[PASS] $Name"
        }
        else {
            Write-Host "[FAIL] $Name"
            $failures.Add($Name)
        }
    }
    catch {
        Write-Host "[FAIL] $Name"
        Write-Host "       $($_.Exception.Message)"
        $failures.Add($Name)
    }
}

function Add-Pending {
    param([string] $Name)
    Write-Host "[PENDING] $Name"
    $pending.Add($Name)
}

function Get-JsonFile {
    param([string] $Path)
    Get-Content -Raw -LiteralPath $Path | ConvertFrom-Json
}

Set-Location $repoRoot

$rootPackage = Get-JsonFile "package.json"
$realPackage = Get-JsonFile "real/package.json"

Test-Requirement "Repo-level npm script build:web exists" {
    [bool]$rootPackage.scripts.'build:web'
}

Test-Requirement "Repo-level npm script patch:unity exists" {
    [bool]$rootPackage.scripts.'patch:unity'
}

Test-Requirement "App build runs Unity wrapper patch before Vite build" {
    $realPackage.scripts.build -match "patch:unity" -and $realPackage.scripts.build -match "vite build"
}

Test-Requirement "Unity wrapper patch script exists" {
    (Test-Path "real/scripts/patch-unity-webgl.ps1") -and (Test-Path "real/scripts/patch-unity-webgl.mjs")
}

Test-Requirement "Deployable artifact directory exists" {
    Test-Path "real/dist"
}

Test-Requirement "Built index.html exists" {
    Test-Path "real/dist/index.html"
}

Test-Requirement "Unity WebGL build directory exists in dist" {
    Test-Path "real/dist/unity-interior/Build"
}

Test-Requirement "Unity WebGL compressed files exist" {
    (Test-Path "real/dist/unity-interior/Build/unity-interior.wasm.gz") -and
    (Test-Path "real/dist/unity-interior/Build/unity-interior.data.gz") -and
    (Test-Path "real/dist/unity-interior/Build/unity-interior.framework.js.gz") -and
    (Test-Path "real/dist/unity-interior/Build/unity-interior.loader.js")
}

Test-Requirement "Unity index fullscreen patch is present in dist" {
    $html = Get-Content -Raw "real/dist/unity-interior/index.html"
    $html.Contains('canvas.style.width = "100vw";') -and
    $html.Contains('canvas.style.height = "100vh";') -and
    -not ($html -match 'width=960|height=600')
}

Test-Requirement "Unity CSS fullscreen patch is present in dist" {
    $css = Get-Content -Raw "real/dist/unity-interior/TemplateData/style.css"
    $css.Contains("#unity-container { position: fixed; inset: 0; width: 100%; height: 100% }") -and
    $css.Contains("#unity-canvas { display: block; width: 100%; height: 100%; background: #1F1F20 }") -and
    $css.Contains("#unity-footer { display: none }")
}

Test-Requirement "No stale build-output Unity files exist in source or dist" {
    $sourceStale = @(Get-ChildItem "real/public/unity-interior/Build" -Filter "build-output.*" -File -ErrorAction SilentlyContinue)
    $distStale = @(Get-ChildItem "real/dist/unity-interior/Build" -Filter "build-output.*" -File -ErrorAction SilentlyContinue)
    ($sourceStale.Count + $distStale.Count) -eq 0
}

Test-Requirement "Docker runtime files exist" {
    (Test-Path "Dockerfile") -and
    (Test-Path ".dockerignore") -and
    (Test-Path "docker/nginx.conf") -and
    (Test-Path "deploy/docker-compose.yml") -and
    (Test-Path "backend/realback/Dockerfile")
}

Test-Requirement "Dockerfile packages built dist into nginx" {
    $dockerfile = Get-Content -Raw "Dockerfile"
    $dockerfile.Contains("FROM nginx:") -and
    $dockerfile.Contains("COPY docker/nginx.conf /etc/nginx/conf.d/default.conf") -and
    $dockerfile.Contains("COPY real/dist /usr/share/nginx/html")
}

Test-Requirement "nginx config has SPA fallback" {
    $nginx = Get-Content -Raw "docker/nginx.conf"
    $nginx.Contains("try_files `$uri `$uri/ /index.html;")
}

Test-Requirement "nginx config has Unity gzip headers" {
    $nginx = Get-Content -Raw "docker/nginx.conf"
    $nginx.Contains("Content-Encoding gzip") -and
    $nginx.Contains("default_type application/wasm") -and
    $nginx.Contains("default_type application/javascript") -and
    $nginx.Contains("default_type application/octet-stream")
}

Test-Requirement "nginx proxies real_tiles to realback" {
    $nginx = Get-Content -Raw "docker/nginx.conf"
    $nginx.Contains("location /real_tiles") -and
    $nginx.Contains("proxy_pass http://realback:8090")
}

Test-Requirement "Frontend uses same-origin real_tiles by default" {
    $main = Get-Content -Raw "real/src/main.ts"
    $main.Contains('?? "/real_tiles"') -and
    -not $main.Contains('http://localhost:8090/real_tiles')
}

Test-Requirement "Docker Compose exposes full local stack" {
    $compose = Get-Content -Raw "deploy/docker-compose.yml"
    $compose.Contains("postgres:") -and
    $compose.Contains("realback:") -and
    $compose.Contains("real-world:") -and
    $compose.Contains("18080:80") -and
    $compose.Contains("restart: unless-stopped")
}

Test-Requirement "Deploy example scripts exist" {
    (Test-Path "deploy/deploy.example.ps1") -and
    (Test-Path "deploy/deploy.example.sh") -and
    (Test-Path "deploy/README.md")
}

Test-Requirement "Deploy examples build before upload or Docker packaging" {
    $ps1 = Get-Content -Raw "deploy/deploy.example.ps1"
    $sh = Get-Content -Raw "deploy/deploy.example.sh"
    $ps1.Contains("npm run build:web") -and
    $sh.Contains("npm run build:web")
}

Test-Requirement "Deploy examples include static rsync upload" {
    $ps1 = Get-Content -Raw "deploy/deploy.example.ps1"
    $sh = Get-Content -Raw "deploy/deploy.example.sh"
    $ps1.Contains("rsync -avz --delete") -and
    $sh.Contains("rsync -avz --delete")
}

Test-Requirement "Deploy examples include Docker image build path" {
    $ps1 = Get-Content -Raw "deploy/deploy.example.ps1"
    $sh = Get-Content -Raw "deploy/deploy.example.sh"
    $ps1.Contains("docker build -t real-world:latest .") -and
    $sh.Contains("docker build -t real-world:latest .")
}

Write-Host ""
Write-Host "Deployment requirements smoke result:"
$totalChecks = 22
Write-Host "  Passed checks: $(($totalChecks - $failures.Count)) / $totalChecks"
Write-Host "  Pending items: $($pending.Count)"
Write-Host "  Failed checks: $($failures.Count)"

if ($failures.Count -gt 0) {
    Write-Host ""
    Write-Host "Failures:"
    foreach ($failure in $failures) {
        Write-Host "  - $failure"
    }
    exit 1
}

exit 0
