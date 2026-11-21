# WISKEY — LICENSE & DISTRIBUTION REQUIREMENTS

**Project Codename:** WISKEY  
**Developer Identity:** **MD Hamee Ali**  
**Lead Legal Classification:** Open-Source Extension & Runtime Patching Suite  
**Primary License:** GNU General Public License v3.0 (GPL-3.0)  

---

## 1. Multi-Tier Licensing & Component Breakdown

Wiskey's architecture consists of distinct software layers, each governed by specific legal frameworks, licensing obligations, and distribution restrictions:

| Software Layer | Origin & Author | Legal Status | Applicable License | Distribution Permissibility |
| :--- | :--- | :--- | :--- | :--- |
| **Wiskey Extensions** | MD Hamee Ali | Original Open-Source Code | GPL-3.0 | ✅ Full Public Source & Binary |
| **PixelBoard Extensions** | Akshay Kadam | Open-Source Foundation | GPL-3.0 | ✅ Full Public Source & Binary |
| **AndroidX / Compose UI**| Google LLC / AOSP | Open-Source Framework | Apache 2.0 | ✅ Full Public Source & Binary |
| **Morphe Framework** | Morphe Team | Open-Source Patcher Tool | GPL-3.0 | ✅ Full Public Source & Binary |
| **Gboard Base Engine** | Google LLC | **Proprietary Commercial**| **Google Proprietary EULA**| ❌ **PROHIBITED FROM PUBLIC BUNDLING** |
| **Gemini Rambler JNI** | Google LLC | **Proprietary Commercial**| **Google Proprietary EULA**| ❌ **PROHIBITED FROM PUBLIC BUNDLING** |
| **TensorFlow / Acoustic Models**| Google LLC | **Proprietary Commercial**| **Google Proprietary EULA**| ❌ **PROHIBITED FROM PUBLIC BUNDLING** |

---

## 2. GPL-3.0 Copyleft Compliance (PixelBoard & Wiskey)

Under the GNU General Public License v3.0 (GPL-3.0):
1. **Source Code Availability:** All modifications, extensions, and smali patch definitions derived from PixelBoard must have their complete, corresponding human-readable source code made publicly available.
   - Fulfilled: The full source code for `WisBubbleService`, `WisBubbleView`, `VoiceAccessibilityService`, `WiskeyRamblerBridge`, `WiskeyThemeManager`, and all terminal adapters is published in `pixelboard-patches/extensions/extension/src/main/java/`.
2. **Attribution & Notice Preservation:** Every source file, build script, and documentation artifact must retain upstream copyright notices:
   - Copyright (C) 2024-2026 Akshay Kadam (@Akshayykadam)
   - Copyright (C) 2026 MD Hamee Ali
3. **No Added Restrictions:** Downstream recipients cannot be subjected to additional restrictions that limit their freedoms under GPL-3.0.

---

## 3. Proprietary Google Gboard Base Binary & Legal Provenance

### 3.1. Google's Proprietary Rights:
The underlying binary APK (`com.android.inputmethod.latin` 18.6.3-arm64-v8a), native shared libraries (`libtensorflow_jni.so`, `libdictation_jni.so`, `libintegrated_shared_object.so`), and acoustic language models are proprietary intellectual property of Google LLC.
- Google Gboard is **not** open-source software.
- The Google Play Terms of Service and Gboard EULA prohibit copying, reverse engineering, decompiling, or redistributing proprietary Google software without explicit authorization.

### 3.2. Interoperability & The "Patcher Safe Harbor" Doctrine:
In modern software copyright law (e.g., *Sega Enterprises Ltd. v. Accolade, Inc.*, *Sony Computer Entertainment, Inc. v. Connectix Corp.*, and *Google LLC v. Oracle America, Inc.*):
1. **Interoperability Exceptions:** Modifying software locally on a user's personal hardware to achieve interoperability (e.g., enabling specialized terminal dictation, accessibility assistance, or physical keyboard support) constitutes legal Fair Use under 17 U.S.C. § 107 and DMCA § 1201(f).
2. **The ReVanced Precedent:**
   - Distributing an unbundled patcher tool that modifies user-supplied binaries locally is legally protected because the distributor never redistributes copyrighted binaries.
   - Distributing pre-patched APKs that bundle proprietary Google binaries infringes Google's exclusive distribution rights under 17 U.S.C. § 106(3).
3. **Wiskey's Compliance Policy:**
   - **Personal Evaluation Phase (Current):** The bundled `Wiskey.apk` is restricted to private on-device testing by the developer and internal testers.
   - **Public Distribution Phase (Future):** Only the unbundled patcher (`wiskey-patcher.py`), patch scripts, and open-source extension source will be publicly distributed. Users supply their own legitimately extracted base APK.

---

## 4. Mandatory Legal Disclaimers & Disclosures

All public releases, documentation, website listings, and repository headers must prominently display the following disclosures:

```markdown
### Legal Notice & Trademark Disclaimer

Wiskey is an independent open-source customization project developed by MD Hamee Ali.
Wiskey is NOT affiliated with, sponsored by, or endorsed by Google LLC.
Android, Google, Gboard, Gemini, and Pixel are registered trademarks of Google LLC.

The Wiskey project does not redistribute, host, or mirror Google proprietary binaries.
All patch definitions and extension source code are distributed under the GNU General
Public License v3.0 (GPL-3.0).
```

---

## 5. Pre-Conditions for Public Distribution

Before any public announcement, open GitHub repository release, or APK distribution:
1. **Unbundled Patcher Operational:** The unbundled patcher (`wiskey-patcher.py`) must be fully functional and tested, eliminating any need for bundled APK distribution.
2. **Proprietary Binaries Purged from Git History:** All pre-patched APKs, Google base APKs, and proprietary native libraries must be excluded from Git tracking via `.gitignore` and purged from public repository history.
3. **Independent Legal Review:** Independent legal counsel specializing in software intellectual property must verify that patch definitions and smali modifications conform to local copyright and Fair Use standards.
4. **No Commercialization:** Wiskey must remain 100% free and open source, with zero monetization, advertisements, or paid licensing tiers.
