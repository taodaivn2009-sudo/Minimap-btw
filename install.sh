#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
chmod +x ./gradlew

echo "[1/2] Downloading Minecraft 1.6.4 assets and preparing BTW CE 3.1.1 dev environment..."
./gradlew --no-daemon prepareBtwDev

echo "[2/2] Done! You can now run: ./gradlew build"
