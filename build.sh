#!/bin/bash
set -e

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
echo "=================================================="
echo "    🎹 WISKEY BUILD — Master Unified Pipeline     "
echo "    Directory: $DIR"
echo "=================================================="

python3 "$DIR/tools/build_wiskey_apk.py"

echo ""
echo "✅ Wiskey APK build successfully completed!"
echo "📦 Output APK: $DIR/output/Wiskey.apk"
echo "📦 Root APK:   $DIR/Wiskey.apk"
echo "📦 Debug APK:  $DIR/app/build/outputs/apk/debug/Wiskey.apk"
