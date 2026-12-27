# Certificat auto-signé de démonstration. Usage : $env:TLS_PASSWORD = "..." ; .\generer-certificat.ps1
if (-not $env:TLS_PASSWORD) { Write-Error "Définir la variable TLS_PASSWORD (6 caractères au moins)"; exit 1 }
$dossier = Join-Path $PSScriptRoot "certs"
New-Item -ItemType Directory -Force $dossier | Out-Null
$p12 = Join-Path $dossier "tour-operator.p12"
$crt = Join-Path $dossier "tour-operator.crt"
foreach ($fichier in $p12, $crt) { if (Test-Path $fichier) { Remove-Item $fichier } }
keytool -genkeypair -alias tour-operator -keyalg RSA -keysize 2048 -validity 365 `
  -dname "CN=localhost" -ext "SAN=dns:localhost,ip:127.0.0.1,dns:orchestrateur,dns:vol,dns:hotel,dns:paiement" `
  -storetype PKCS12 -keystore $p12 -storepass:env TLS_PASSWORD
if ($LASTEXITCODE -ne 0) { exit 1 }
keytool -exportcert -rfc -alias tour-operator -keystore $p12 -storepass:env TLS_PASSWORD -file $crt
if ($LASTEXITCODE -ne 0) { exit 1 }
Write-Host "Fichiers créés dans tls/certs : tour-operator.p12 (clé privée, à ne pas partager) et tour-operator.crt"
