#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FRONTEND_DIR="$ROOT_DIR/frontend"
BACKEND_DIR="$ROOT_DIR/backend"
STATIC_DIR="$BACKEND_DIR/src/main/resources/static"
RELEASE_DIR="$ROOT_DIR/dist/FerreteriaVM-Release"

echo "=== [1/4] Compilando Frontend SPA standalone ==="
cd "$FRONTEND_DIR"
npm run build:standalone

echo "=== [2/4] Copiando activos estáticos hacia Spring Boot ==="
rm -rf "$STATIC_DIR"
mkdir -p "$STATIC_DIR"
cp -R "$FRONTEND_DIR/dist/client/"* "$STATIC_DIR/"

if [ ! -f "$STATIC_DIR/index.html" ]; then
  if [ -f "$STATIC_DIR/_shell.html" ]; then
    mv "$STATIC_DIR/_shell.html" "$STATIC_DIR/index.html"
  else
    echo "ERROR: No se encontró index.html ni _shell.html en $FRONTEND_DIR/dist/client/" >&2
    exit 1
  fi
fi

echo "=== [3/4] Empaquetando Single-JAR ejecutable (Spring Boot) ==="
cd "$BACKEND_DIR"
mvn -DskipTests package

JAR_PATH="$(find "$BACKEND_DIR/target" -maxdepth 1 -type f -name 'ferreteria-vm-api-*.jar' ! -name '*.original' | head -n 1)"
if [ -z "$JAR_PATH" ] || [ ! -f "$JAR_PATH" ]; then
  echo "ERROR: No se encontró el JAR ejecutable en $BACKEND_DIR/target/" >&2
  exit 1
fi

echo "=== [4/4] Ensamblando paquete portable en $RELEASE_DIR ==="
rm -rf "$RELEASE_DIR"
mkdir -p "$RELEASE_DIR/app" "$RELEASE_DIR/config" "$RELEASE_DIR/logs" "$RELEASE_DIR/backups"

cp "$JAR_PATH" "$RELEASE_DIR/app/ferreteria-vm.jar"
cp "$ROOT_DIR/deploy/windows/FerreteriaVM.xml" "$RELEASE_DIR/app/FerreteriaVM.xml"
cp "$ROOT_DIR/deploy/windows/ferreteria.env.example" "$RELEASE_DIR/config/ferreteria.env.example"
cp "$ROOT_DIR/deploy/windows/Asistente-Instalacion.bat" "$RELEASE_DIR/Asistente-Instalacion.bat"
cp "$ROOT_DIR/deploy/windows/asistente.ps1" "$RELEASE_DIR/asistente.ps1"
cp "$ROOT_DIR/deploy/windows/instalar.ps1" "$RELEASE_DIR/instalar.ps1"
cp "$ROOT_DIR/deploy/windows/actualizar.ps1" "$RELEASE_DIR/actualizar.ps1"
cp "$ROOT_DIR/deploy/windows/desinstalar.ps1" "$RELEASE_DIR/desinstalar.ps1"
cp "$ROOT_DIR/deploy/windows/crear-acceso-lan.ps1" "$RELEASE_DIR/crear-acceso-lan.ps1"
cp "$ROOT_DIR/docs/instalacion-windows-lan.md" "$RELEASE_DIR/instalacion-windows-lan.md"

if [ -f "$FRONTEND_DIR/public/favicon.ico" ]; then
  cp "$FRONTEND_DIR/public/favicon.ico" "$RELEASE_DIR/app/ferreteria-vm.ico"
elif [ -f "$STATIC_DIR/favicon.ico" ]; then
  cp "$STATIC_DIR/favicon.ico" "$RELEASE_DIR/app/ferreteria-vm.ico"
fi

if [ -f "$ROOT_DIR/vendor/WinSW-x64.exe" ]; then
  cp "$ROOT_DIR/vendor/WinSW-x64.exe" "$RELEASE_DIR/app/FerreteriaVM.exe"
fi
if [ -d "$ROOT_DIR/vendor/jre" ]; then
  mkdir -p "$RELEASE_DIR/runtime/jre"
  cp -R "$ROOT_DIR/vendor/jre/"* "$RELEASE_DIR/runtime/jre/"
fi

echo "Release listo en: $RELEASE_DIR"
