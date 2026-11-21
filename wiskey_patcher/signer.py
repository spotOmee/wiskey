"""
Wiskey Patcher — 4-Byte Page Alignment (zipalign) & User Cryptographic Signing (apksigner)
Author: MD Hamee Ali
License: GNU General Public License v3.0 (GPL-3.0)
"""

import os
import sys
import shutil
import subprocess
from dataclasses import dataclass
from typing import Optional, Dict, Any
from .common import (
    which,
    run_command,
    print_step,
    print_success,
    print_error,
    print_warning,
    print_info,
)

@dataclass
class KeystoreConfig:
    keystore_path: str
    key_alias: str
    store_pass: str
    key_pass: str

class Signer:
    """Manages 4-byte memory-mapped zipalign, local keystore generation, and apksigner signing."""

    def __init__(self, workspace_root: Optional[str] = None):
        if workspace_root:
            self.workspace_root = os.path.abspath(workspace_root)
        else:
            self.workspace_root = os.path.abspath(
                os.path.join(os.path.dirname(__file__), "..")
            )
        self.zipalign_bin = which("zipalign") or "zipalign"
        self.apksigner_bin = which("apksigner") or "apksigner"
        self.keytool_bin = which("keytool") or "keytool"

    def align(self, input_apk: str, output_aligned_apk: str) -> str:
        """
        Runs zipalign with 16 KiB page alignment (-P 16 -f -v 4) when supported by build-tools,
        falling back to standard 4 KiB page alignment (-f -p 4) on older toolchains.
        """
        from .alignment_auditor import AlignmentAuditor
        auditor = AlignmentAuditor()
        supports_p16 = auditor.check_zipalign_supports_p16()

        os.makedirs(os.path.dirname(os.path.abspath(output_aligned_apk)), exist_ok=True)

        if supports_p16:
            print_step(5, "Page Alignment (zipalign -P 16 -f -v 4: 16 KiB Alignment)")
            print_info(f"Aligning APK to 16 KiB native library page boundaries: {os.path.basename(input_apk)}...")
            cmd = [self.zipalign_bin, "-P", "16", "-f", "-v", "4", input_apk, output_aligned_apk]
            cmd_verify = [self.zipalign_bin, "-c", "-P", "16", "-v", "4", output_aligned_apk]
        else:
            print_step(5, "Page Alignment (zipalign -f -p 4: 4 KiB Page Alignment)")
            print_info(f"Aligning APK with standard 4-byte/4 KiB page boundaries: {os.path.basename(input_apk)}...")
            print_warning("Local build-tools lacks '-P 16' flag; standard 4 KiB alignment applied.")
            cmd = [self.zipalign_bin, "-f", "-p", "4", input_apk, output_aligned_apk]
            cmd_verify = [self.zipalign_bin, "-c", "-v", "4", output_aligned_apk]

        res = run_command(cmd)
        if res.returncode != 0:
            raise RuntimeError(f"zipalign failed: {res.stderr}")

        res_v = run_command(cmd_verify)
        if res_v.returncode != 0:
            raise RuntimeError(f"zipalign verification failed: {res_v.stderr}")

        aligned_size = os.path.getsize(output_aligned_apk)
        print_success(f"Page alignment verified ({'16 KiB' if supports_p16 else '4 KiB'}, {aligned_size:,} bytes)")
        return output_aligned_apk

    def ensure_keystore(
        self,
        keystore_path: Optional[str] = None,
        key_alias: Optional[str] = None,
        store_pass: Optional[str] = None,
        key_pass: Optional[str] = None,
    ) -> KeystoreConfig:
        """
        Ensures a valid keystore exists. If not provided or not present, generates
        a local 2048-bit RSA release key under ~/.wiskey/ or tools/patcher-data/.
        """
        if not keystore_path:
            # Check environment variable or fallback to user home ~/.wiskey/
            user_home = os.path.expanduser("~")
            default_user_ks = os.path.join(user_home, ".wiskey", "wiskey-user.keystore")
            keystore_path = os.environ.get("WISKEY_KEYSTORE_PATH") or default_user_ks
            key_alias = key_alias or os.environ.get("WISKEY_KEY_ALIAS") or "wiskey"
            store_pass = store_pass or os.environ.get("WISKEY_STOREPASS") or "wiskey"
            key_pass = key_pass or os.environ.get("WISKEY_KEYPASS") or "wiskey"
        else:
            key_alias = key_alias or os.environ.get("WISKEY_KEY_ALIAS") or "wiskey"
            store_pass = store_pass or os.environ.get("WISKEY_STOREPASS") or "wiskey"
            key_pass = key_pass or os.environ.get("WISKEY_KEYPASS") or "wiskey"

        keystore_path = os.path.abspath(keystore_path)
        os.makedirs(os.path.dirname(keystore_path), exist_ok=True)

        if os.path.exists(keystore_path):
            # Verify existing keystore password validity
            cmd_check = [
                self.keytool_bin,
                "-list",
                "-keystore", keystore_path,
                "-storepass", store_pass,
            ]
            res_check = run_command(cmd_check)
            if res_check.returncode != 0:
                user_home = os.path.expanduser("~")
                default_user_ks = os.path.abspath(os.path.join(user_home, ".wiskey", "wiskey-user.keystore"))
                if os.path.abspath(keystore_path) == default_user_ks:
                    print_warning(f"Default keystore has mismatched credentials. Regenerating cleanly at {keystore_path}...")
                    os.remove(keystore_path)
                else:
                    raise RuntimeError(
                        f"Existing keystore at {keystore_path} cannot be opened with the provided password: {res_check.stderr}"
                    )

        if not os.path.exists(keystore_path):
            print_info(f"Generating new local RSA 2048 signing keystore at {keystore_path}...")
            cmd_gen = [
                self.keytool_bin,
                "-genkeypair",
                "-keystore", keystore_path,
                "-alias", key_alias,
                "-keyalg", "RSA",
                "-keysize", "2048",
                "-validity", "10000",
                "-storepass", store_pass,
                "-keypass", key_pass,
                "-dname", "CN=Wiskey User, OU=Wiskey, O=MD Hamee Ali Open Source, C=US",
            ]
            res = run_command(cmd_gen)
            if res.returncode != 0:
                raise RuntimeError(f"keytool failed to generate signing key: {res.stderr}")
            print_success(f"Generated user signing key (alias: {key_alias})")
        else:
            print_info(f"Using existing signing keystore: {keystore_path}")

        return KeystoreConfig(
            keystore_path=keystore_path,
            key_alias=key_alias,
            store_pass=store_pass,
            key_pass=key_pass,
        )

    def sign(
        self,
        aligned_apk: str,
        keystore_config: KeystoreConfig,
        output_apk: Optional[str] = None,
    ) -> str:
        """
        Signs the aligned APK using apksigner with v1, v2, v3 signature schemes enabled.
        """
        print_step(6, "Cryptographic Signing (apksigner)")
        target_apk = aligned_apk
        if output_apk and os.path.abspath(output_apk) != os.path.abspath(aligned_apk):
            os.makedirs(os.path.dirname(os.path.abspath(output_apk)), exist_ok=True)
            shutil.copyfile(aligned_apk, output_apk)
            target_apk = output_apk

        print_info(f"Signing {os.path.basename(target_apk)} with alias '{keystore_config.key_alias}'...")
        sign_cmd = [
            self.apksigner_bin, "sign",
            "--ks", keystore_config.keystore_path,
            "--ks-pass", f"pass:{keystore_config.store_pass}",
            "--key-pass", f"pass:{keystore_config.key_pass}",
            "--ks-key-alias", keystore_config.key_alias,
            "--v1-signing-enabled", "true",
            "--v2-signing-enabled", "true",
            "--v3-signing-enabled", "true",
            target_apk,
        ]
        res_sign = run_command(sign_cmd)
        if res_sign.returncode != 0:
            raise RuntimeError(f"apksigner sign failed: {res_sign.stderr}")

        # Quick verify
        verify_cmd = [self.apksigner_bin, "verify", target_apk]
        res_ver = run_command(verify_cmd)
        if res_ver.returncode != 0:
            raise RuntimeError(f"apksigner verify failed on newly signed APK: {res_ver.stderr}")

        print_success(f"APK successfully signed with v1, v2, and v3 schemes: {target_apk}")
        return target_apk
