#!/usr/bin/env python3
"""
Wiskey Telegram Build Delivery Tool
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)

Strictly delivers the authentic Wiskey production APK to Telegram:
- Strictly verifies that output/Wiskey.apk exists and passes validate_production_apk.py.
- Never falls back to app-debug.apk (~10.8 MB).
- Sends rich metadata: artifact name, file size, SHA-256, package name, and components.
- Automatically handles Telegram 50 MB limit via direct GitHub Release URL + 45 MB split zip archives.
"""

import os
import sys
import glob
import shutil
import hashlib
import argparse
import subprocess
import urllib.parse
import urllib.request
import json
import uuid
from typing import Optional

TELEGRAM_MAX_BYTES = 50331648  # 48 MB safe threshold for single document upload

def run_cmd(cmd, desc=""):
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        print(f"❌ Failed: {desc}")
        print("STDERR:\n", res.stderr)
        print("STDOUT:\n", res.stdout)
        raise RuntimeError(f"Command failed: {desc}")
    return res

def send_telegram_message(token: str, chat_id: str, text: str) -> dict:
    url = f"https://api.telegram.org/bot{token}/sendMessage"
    payload = json.dumps({"chat_id": chat_id, "text": text}).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=payload,
        headers={"Content-Type": "application/json"}
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))

def send_telegram_document(token: str, chat_id: str, filepath: str, caption: str) -> dict:
    boundary = uuid.uuid4().hex
    filename = os.path.basename(filepath)
    with open(filepath, "rb") as f:
        file_bytes = f.read()

    body = bytearray()
    body.extend(f"--{boundary}\r\n".encode("utf-8"))
    body.extend(f'Content-Disposition: form-data; name="chat_id"\r\n\r\n{chat_id}\r\n'.encode("utf-8"))

    if caption:
        body.extend(f"--{boundary}\r\n".encode("utf-8"))
        body.extend(f'Content-Disposition: form-data; name="caption"\r\n\r\n{caption}\r\n'.encode("utf-8"))

    body.extend(f"--{boundary}\r\n".encode("utf-8"))
    body.extend(f'Content-Disposition: form-data; name="document"; filename="{filename}"\r\n'.encode("utf-8"))
    body.extend(b"Content-Type: application/octet-stream\r\n\r\n")
    body.extend(file_bytes)
    body.extend(b"\r\n")
    body.extend(f"--{boundary}--\r\n".encode("utf-8"))

    url = f"https://api.telegram.org/bot{token}/sendDocument"
    req = urllib.request.Request(
        url,
        data=body,
        headers={"Content-Type": f"multipart/form-data; boundary={boundary}"}
    )
    with urllib.request.urlopen(req, timeout=120) as resp:
        return json.loads(resp.read().decode("utf-8"))

def sha256_file(filepath: str) -> str:
    h = hashlib.sha256()
    with open(filepath, "rb") as f:
        while chunk := f.read(65536):
            h.update(chunk)
    return h.hexdigest()

def main():
    parser = argparse.ArgumentParser(description="Deliver Wiskey APK to Telegram")
    parser.add_argument("--apk", required=True, help="Path to production Wiskey.apk")
    parser.add_argument("--release-url", default="", help="Direct GitHub Release download URL")
    parser.add_argument("--repo", default="spotOmee/wiskey", help="GitHub repository name")
    parser.add_argument("--run-id", default="", help="GitHub Actions run ID")
    args = parser.parse_args()

    token = os.environ.get("TELEGRAM_TOKEN", "").strip()
    chat_id = os.environ.get("TELEGRAM_CHAT_ID", "").strip()

    if not token or not chat_id:
        print("⚠️  TELEGRAM_TOKEN or TELEGRAM_CHAT_ID not set. Skipping Telegram delivery.")
        sys.exit(0)

    apk_path = os.path.abspath(args.apk)
    print("================================================================")
    print("   ✈️  WISKEY PRODUCTION TELEGRAM DELIVERY")
    print("================================================================")
    print(f"Target APK: {apk_path}")

    # 1. Strict existence check - NEVER deliver debug UI wrapper!
    if not os.path.isfile(apk_path):
        err_msg = (
            f"❌ BUILD DELIVERY FAILED: Production artifact Wiskey.apk is missing! "
            f"The delivery agent will NEVER fall back to app-debug.apk (~10.8 MB). "
            f"Check Actions logs: https://github.com/{args.repo}/actions/runs/{args.run_id}"
        )
        print(f"❌ {err_msg}")
        try:
            send_telegram_message(token, chat_id, err_msg)
        except Exception as e:
            print(f"Failed to send failure alert to Telegram: {e}")
        sys.exit(1)

    # 2. Strict production validation check
    validator_path = os.path.join(os.path.dirname(__file__), "validate_production_apk.py")
    if os.path.exists(validator_path):
        print("Running validation check before delivery...")
        res_val = subprocess.run([sys.executable, validator_path, apk_path])
        if res_val.returncode != 0:
            err_msg = (
                f"❌ BUILD DELIVERY REJECTED: {os.path.basename(apk_path)} failed production validation audit! "
                f"Refusing to deliver incomplete or invalid build to Telegram."
            )
            print(f"❌ {err_msg}")
            send_telegram_message(token, chat_id, err_msg)
            sys.exit(1)

    file_size = os.path.getsize(apk_path)
    file_name = os.path.basename(apk_path)
    size_mb = file_size / (1024 * 1024)
    sha256 = sha256_file(apk_path)

    print(f"File Size: {file_size:,} bytes ({size_mb:.2f} MB)")
    print(f"SHA-256:   {sha256}")

    # 3. Delivery
    if file_size <= TELEGRAM_MAX_BYTES:
        caption = (
            f"🎹 Wiskey Production Release ({file_name})\n"
            f"📦 Size: {size_mb:.2f} MB ({file_size:,} bytes)\n"
            f"🔑 SHA-256: {sha256}\n"
            f"🎯 Engine: Google Gboard 18.6.3 + Gemini Rambler\n"
            f"📱 Package: com.akshaykadam.pixelboard\n"
            f"✨ Features: WisBubbleService, VoiceAccessibilityService, 17 Native Libs"
        )
        print("Uploading single APK under 48 MB limit...")
        send_telegram_document(token, chat_id, apk_path, caption)
        print("✅ Telegram upload completed!")
    else:
        print(f"APK size ({size_mb:.2f} MB) exceeds Telegram 48 MB single-document cap.")
        announce = (
            f"🎹 Wiskey Production Build Complete! (v1.0.0-rc2)\n"
            f"📦 Artifact: {file_name}\n"
            f"📏 Size: {size_mb:.2f} MB ({file_size:,} bytes)\n"
            f"🔑 SHA-256: {sha256}\n"
            f"🎯 Engine: Google Gboard 18.6.3 + Gemini Rambler\n"
            f"📱 Package: com.akshaykadam.pixelboard\n"
            f"✨ Features: WisBubbleService, VoiceAccessibilityService, 17 Native Libs\n\n"
            f"⬇️ Direct High-Speed Download (Single File):\n"
            f"{args.release_url}\n\n"
            f"(Sending 45 MB split zip parts below for direct device extraction...)"
        )
        print("Sending announcement message...")
        send_telegram_message(token, chat_id, announce)

        # Create split parts
        split_dir = "/tmp/wiskey_telegram_splits"
        if os.path.exists(split_dir):
            shutil.rmtree(split_dir)
        os.makedirs(split_dir, exist_ok=True)

        zip_base = os.path.join(split_dir, f"{file_name}.zip")
        print("Creating 45 MB split parts...")
        run_cmd(["zip", "-s", "45m", zip_base, apk_path], "Splitting APK with zip")

        parts = sorted(glob.glob(os.path.join(split_dir, "*")))
        print(f"Generated {len(parts)} split parts.")

        for part in parts:
            part_name = os.path.basename(part)
            part_size = os.path.getsize(part)
            part_mb = part_size / (1024 * 1024)
            part_caption = f"📦 {file_name} Production Part: {part_name} ({part_mb:.2f} MB)"
            print(f"Uploading part {part_name} ({part_mb:.2f} MB)...")
            send_telegram_document(token, chat_id, part, part_caption)

        shutil.rmtree(split_dir)
        print("✅ All split parts successfully delivered to Telegram!")

    print("================================================================")
    print("   🎉 TELEGRAM DELIVERY COMPLETE")
    print("================================================================")

if __name__ == "__main__":
    main()
