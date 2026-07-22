param(
    [string] $Target = "user@example.com:/var/www/real-world/",
    [switch] $Docker
)

$ErrorActionPreference = "Stop"
$repoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")

Push-Location $repoRoot
try {
    npm run build:web

    if ($Docker) {
        docker build -t real-world:latest .
        Write-Host "Docker image built as real-world:latest."
        Write-Host "Copy or push the image, then run deploy/docker-compose.yml on the server."
        exit 0
    }

    if (Get-Command rsync -ErrorAction SilentlyContinue) {
        rsync -avz --delete "real/dist/" $Target
    }
    else {
        Write-Host "rsync was not found. Falling back to scp without delete support."
        scp -r "real/dist/*" $Target
    }
}
finally {
    Pop-Location
}
