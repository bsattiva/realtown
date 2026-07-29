Set-Location "C:\Users\Maxim.Karpov\projects\backend\brickback"

docker compose up -d --build springboot

$env:RUN_E2E = "true"
.\mvnw.cmd -q -Dtest=RegistrationEmailVerificationE2ETest test
$exitCode = $LASTEXITCODE

Remove-Item Env:\RUN_E2E -ErrorAction SilentlyContinue

Write-Host ""
if ($exitCode -eq 0) {
    Write-Host "E2E test passed." -ForegroundColor Green
} else {
    Write-Host "E2E test failed. Exit code: $exitCode" -ForegroundColor Red
}

Write-Host ""
Read-Host "Press Enter to close"

exit $exitCode
