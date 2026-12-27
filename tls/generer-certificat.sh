#!/bin/sh
# Certificat auto-signé de démonstration. Usage : TLS_PASSWORD=... ./generer-certificat.sh
set -e
: "${TLS_PASSWORD:?Définir TLS_PASSWORD (6 caractères au moins)}"
export TLS_PASSWORD
mkdir -p "$(dirname "$0")/certs"
cd "$(dirname "$0")/certs"
rm -f tour-operator.p12 tour-operator.crt
keytool -genkeypair -alias tour-operator -keyalg RSA -keysize 2048 -validity 365 \
  -dname "CN=localhost" -ext "SAN=dns:localhost,ip:127.0.0.1,dns:orchestrateur,dns:vol,dns:hotel,dns:paiement" \
  -storetype PKCS12 -keystore tour-operator.p12 -storepass:env TLS_PASSWORD
keytool -exportcert -rfc -alias tour-operator -keystore tour-operator.p12 -storepass:env TLS_PASSWORD -file tour-operator.crt
chmod 644 tour-operator.p12
echo "Fichiers créés dans tls/certs : tour-operator.p12 (clé privée, à ne pas partager) et tour-operator.crt"
