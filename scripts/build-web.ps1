$ErrorActionPreference = "Stop"

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
$appRoot = Join-Path $repoRoot "real"
$bundledNodeBin = Join-Path $env:USERPROFILE ".cache\codex-runtimes\codex-primary-runtime\dependencies\node\bin"
if (Test-Path (Join-Path $bundledNodeBin "node.exe")) {
    $env:PATH = "$bundledNodeBin;$env:PATH"
}

Push-Location $appRoot
try {
    & npm.cmd run build:web
    if ($LASTEXITCODE -ne 0) {
        throw "npm run build:web failed with exit code $LASTEXITCODE."
    }
}
finally {
    Pop-Location
}
