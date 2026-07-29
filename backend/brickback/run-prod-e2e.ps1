$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $projectRoot

$envFile = Join-Path $projectRoot ".env"

if (Test-Path $envFile) {
    Get-Content $envFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -eq "" -or $line.StartsWith("#")) {
            return
        }

        $separatorIndex = $line.IndexOf("=")
        if ($separatorIndex -lt 1) {
            return
        }

        $name = $line.Substring(0, $separatorIndex).Trim()
        $value = $line.Substring($separatorIndex + 1).Trim()

        if (($value.StartsWith('"') -and $value.EndsWith('"')) -or
            ($value.StartsWith("'") -and $value.EndsWith("'"))) {
            $value = $value.Substring(1, $value.Length - 2)
        }

        [Environment]::SetEnvironmentVariable($name, $value, "Process")
    }
}

$env:RUN_PROD_E2E = "true"
if (-not $env:PROD_E2E_BASE_URL) {
    $env:PROD_E2E_BASE_URL = "https://testomedi.com"
}
if (-not $env:PROD_E2E_HEADLESS) {
    $env:PROD_E2E_HEADLESS = "false"
}
if (-not $env:PROD_E2E_VERIFY_RESET_EMAIL) {
    $env:PROD_E2E_VERIFY_RESET_EMAIL = "false"
}

$missing = @()
if (-not $env:PROD_E2E_EMAIL) {
    $missing += "PROD_E2E_EMAIL"
}
if (-not $env:PROD_E2E_TEST_ADMIN_TOKEN) {
    $missing += "PROD_E2E_TEST_ADMIN_TOKEN"
}
if ($env:PROD_E2E_VERIFY_RESET_EMAIL -eq "true" -and
    -not $env:PROD_E2E_MAIL_PASSWORD -and
    -not $env:MAIL_PASSWORD) {
    $missing += "PROD_E2E_MAIL_PASSWORD or MAIL_PASSWORD"
}

if ($missing.Count -gt 0) {
    Write-Host ""
    Write-Host "Missing required prod e2e variables in .env:" -ForegroundColor Red
    $missing | ForEach-Object { Write-Host "  $_" -ForegroundColor Red }
    Write-Host ""
    Write-Host "Add them to .env, then run this again." -ForegroundColor Yellow
    Write-Host ""
    Read-Host "Press Enter to close"
    exit 1
}

Write-Host ""
Write-Host "Running prod smoke test against $env:PROD_E2E_BASE_URL" -ForegroundColor Cyan
Write-Host "Test email: $env:PROD_E2E_EMAIL" -ForegroundColor Cyan
Write-Host "Verify reset email inbox: $env:PROD_E2E_VERIFY_RESET_EMAIL" -ForegroundColor Cyan
Write-Host ""

.\mvnw.cmd -q -Dtest=ProdWalledSmokeE2ETest test
$exitCode = $LASTEXITCODE

Write-Host ""
if ($exitCode -eq 0) {
    Write-Host "Prod smoke test passed." -ForegroundColor Green
} else {
    Write-Host "Prod smoke test failed. Exit code: $exitCode" -ForegroundColor Red
}

Write-Host ""
Read-Host "Press Enter to close"

exit $exitCode
