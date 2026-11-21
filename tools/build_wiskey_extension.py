#!/usr/bin/env python3
import os
import sys
import shutil
import zipfile
import subprocess
import xml.etree.ElementTree as ET

BASE_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
EXT_DIR = os.path.join(BASE_DIR, "pixelboard-patches/extensions/extension")
SRC_JAVA_DIR = os.path.join(EXT_DIR, "src/main/java")
SETTINGS_XML = os.path.join(EXT_DIR, "src/main/settings-text/gboard_settings_text.xml")
MPP_PATH = os.path.join(BASE_DIR, "patches/PixelBoard.mpp")

WORK_DIR = "/tmp/wiskey_build"
GEN_SRC_DIR = os.path.join(WORK_DIR, "gen_src")
CLASSES_DIR = os.path.join(WORK_DIR, "classes")
OUT_DEX_DIR = os.path.join(WORK_DIR, "out_dex")

ANDROID_JAR = "/home/tools/android.jar"
R8_JAR = "/home/tools/r8.jar"

def main():
    print("=== 🚀 Building Wiskey Extension DEX ===")
    
    # 0. Clean work dir
    if os.path.exists(WORK_DIR):
        shutil.rmtree(WORK_DIR)
    os.makedirs(GEN_SRC_DIR, exist_ok=True)
    os.makedirs(CLASSES_DIR, exist_ok=True)
    os.makedirs(OUT_DEX_DIR, exist_ok=True)

    # 1. Extract existing R fields from original pixelboard-patches.rve
    print("📋 Extracting original R fields...")
    orig_rve = "/tmp/extensions/pixelboard-patches.rve"
    if not os.path.exists(orig_rve):
        with zipfile.ZipFile(MPP_PATH) as z:
            z.extract("extensions/pixelboard-patches.rve", "/tmp")

    dexdump_out = subprocess.check_output(
        ["/apex/com.android.art/bin/dexdump", orig_rve]
    ).decode("utf-8", errors="ignore")

    r_classes = {}
    curr_class = None
    curr_field = None
    for line in dexdump_out.splitlines():
        if "Class descriptor" in line and "Lcom/akshaykadam/pixelboard/extension/R" in line:
            parts = line.split("'Lcom/akshaykadam/pixelboard/extension/")[1].split(";")[0]
            curr_class = parts
            if curr_class not in r_classes:
                r_classes[curr_class] = []
            curr_field = None
            continue
        if curr_class and line.strip().startswith("Class #"):
            curr_class = None
            curr_field = None
            continue
        if curr_class:
            if "name          :" in line:
                curr_field = line.split(":", 1)[1].strip().strip("'")
            elif "value         :" in line and curr_field:
                val = line.split(":", 1)[1].strip()
                r_classes[curr_class].append((curr_field, val))
                curr_field = None

    # Write R.java
    r_pkg_dir = os.path.join(GEN_SRC_DIR, "com/akshaykadam/pixelboard/extension")
    os.makedirs(r_pkg_dir, exist_ok=True)
    r_java_path = os.path.join(r_pkg_dir, "R.java")
    with open(r_java_path, "w", encoding="utf-8") as f:
        f.write("package com.akshaykadam.pixelboard.extension;\n\n")
        f.write("public final class R {\n")
        f.write("    private R() {}\n\n")
        
        for sub in ["color", "drawable", "string"]:
            full_sub = f"R${sub}"
            f.write(f"    public static final class {sub} {{\n")
            fields = r_classes.get(full_sub, [])
            for fname, fval in fields:
                f.write(f"        public static final int {fname} = {fval};\n")
            f.write("    }\n\n")
        f.write("}\n")
    print(f"✅ Generated R.java with {sum(len(v) for v in r_classes.values())} resources")

    # 2. Write BuildConfig.java
    buildconfig_path = os.path.join(r_pkg_dir, "BuildConfig.java")
    with open(buildconfig_path, "w", encoding="utf-8") as f:
        f.write("""package com.akshaykadam.pixelboard.extension;

public final class BuildConfig {
    public static final boolean DEBUG = false;
    public static final String APPLICATION_ID = "com.akshaykadam.pixelboard.extension";
    public static final String BUILD_TYPE = "release";
    public static final int VERSION_CODE = -1;
    public static final String VERSION_NAME = "";
    public static final String PATCH_AUTHOR = "MD Hamee Ali";
    public static final String PATCH_AUTHOR_URL = "https://github.com/Akshayykadam";
    public static final String PATCH_REPOSITORY_URL = "https://github.com/Akshayykadam/PixelBoard";
    public static final String PATCH_VERSION = "1.3.5";
}
""")
    print("✅ Generated BuildConfig.java (Author: MD Hamee Ali)")

    # 3. Generate GboardSettingsTextCatalog.java
    tree = ET.parse(SETTINGS_XML)
    root = tree.getroot()
    locales = root.attrib["locales"].split()
    string_entries = []
    for elem in root:
        if elem.tag == "string":
            name = elem.attrib["name"]
            trans = {}
            for tr in elem.findall("translation"):
                trans[tr.attrib["locale"]] = tr.text or ""
            en_val = trans.get("en", "")
            for loc in locales:
                if loc not in trans or not trans[loc].strip():
                    trans[loc] = en_val
            string_entries.append((name, trans))

    catalog_dir = os.path.join(GEN_SRC_DIR, "com/akshaykadam/pixelboard/extension/settings")
    os.makedirs(catalog_dir, exist_ok=True)
    catalog_path = os.path.join(catalog_dir, "GboardSettingsTextCatalog.java")
    
    with open(catalog_path, "w", encoding="utf-8") as f:
        f.write("""package com.akshaykadam.pixelboard.extension.settings;

import java.util.HashMap;
import java.util.Map;
import com.akshaykadam.pixelboard.extension.R;

final class GboardSettingsTextCatalog {
    private static final Map<String, Map<Integer, String>> CATALOGS = createCatalogs();
    private static final Map<Integer, String> ENGLISH = CATALOGS.get("en");

    private GboardSettingsTextCatalog() {}

    static String template(int resId, String languageTag) {
        if (languageTag != null) {
            Map<Integer, String> catalog = CATALOGS.get(languageTag);
            if (catalog != null) {
                String text = catalog.get(resId);
                if (text != null) return text;
            }
        }
        return ENGLISH != null ? ENGLISH.get(resId) : null;
    }

    static String quantityTemplate(int resId, String languageTag, int quantity) {
        return null;
    }

    private static Map<String, Map<Integer, String>> createCatalogs() {
        Map<String, Map<Integer, String>> catalogs = new HashMap<>();
""")
        for loc in locales:
            f.write(f'        {{\n            Map<Integer, String> map = new HashMap<>();\n')
            for name, trans in string_entries:
                escaped = trans[loc].replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n").replace("\r", "\\r")
                f.write(f'            map.put(R.string.{name}, "{escaped}");\n')
            f.write(f'            catalogs.put("{loc}", map);\n        }}\n')
        f.write("""        return catalogs;
    }
}
""")
    print("✅ Generated GboardSettingsTextCatalog.java")

    # 4. Gather all java source files
    all_sources = []
    for root_dir, _, files in os.walk(SRC_JAVA_DIR):
        for file in files:
            if file.endswith(".java"):
                all_sources.append(os.path.join(root_dir, file))
    for root_dir, _, files in os.walk(GEN_SRC_DIR):
        for file in files:
            if file.endswith(".java"):
                all_sources.append(os.path.join(root_dir, file))

    print(f"📦 Total source files to compile: {len(all_sources)}")

    # 5. Compile with javac
    print("⚙️  Compiling with javac...")
    sources_file = os.path.join(WORK_DIR, "sources.txt")
    with open(sources_file, "w", encoding="utf-8") as f:
        for s in all_sources:
            f.write(s + "\n")

    cmd_javac = [
        "javac",
        "-cp", ANDROID_JAR,
        "-d", CLASSES_DIR,
        "-source", "17",
        "-target", "17",
        "-encoding", "UTF-8",
        f"@{sources_file}"
    ]
    res = subprocess.run(cmd_javac, capture_output=True, text=True)
    if res.returncode != 0:
        print("❌ javac compilation failed:")
        print(res.stderr)
        sys.exit(1)
    print("✅ javac compilation succeeded!")

    # 6. Run D8 to convert .class files to DEX
    print("⚙️  Running D8 to produce classes.dex...")
    class_files = []
    for root_dir, _, files in os.walk(CLASSES_DIR):
        for file in files:
            if file.endswith(".class"):
                class_files.append(os.path.join(root_dir, file))

    class_list_file = os.path.join(WORK_DIR, "classes_list.txt")
    with open(class_list_file, "w", encoding="utf-8") as f:
        for c in class_files:
            f.write(c + "\n")

    cmd_d8 = [
        "java",
        "-cp", R8_JAR,
        "com.android.tools.r8.D8",
        "--lib", ANDROID_JAR,
        "--min-api", "29",
        "--output", OUT_DEX_DIR,
        f"@{class_list_file}"
    ]
    res_d8 = subprocess.run(cmd_d8, capture_output=True, text=True)
    if res_d8.returncode != 0:
        print("❌ D8 failed:")
        print(res_d8.stderr)
        sys.exit(1)

    built_dex = os.path.join(OUT_DEX_DIR, "classes.dex")
    if not os.path.exists(built_dex):
        print("❌ classes.dex not found in output directory")
        sys.exit(1)

    dex_size = os.path.getsize(built_dex)
    print(f"✅ classes.dex produced: {dex_size:,} bytes")

    # 7. Update extensions/pixelboard-patches.rve inside patches/PixelBoard.mpp
    print("📦 Packaging into patches/PixelBoard.mpp...")
    tmp_mpp = os.path.join(WORK_DIR, "PixelBoard.mpp")
    with zipfile.ZipFile(MPP_PATH, "r") as zin:
        with zipfile.ZipFile(tmp_mpp, "w", compression=zipfile.ZIP_DEFLATED) as zout:
            for item in zin.infolist():
                if item.filename == "extensions/pixelboard-patches.rve":
                    continue
                zout.writestr(item, zin.read(item.filename))
            with open(built_dex, "rb") as f_dex:
                zout.writestr("extensions/pixelboard-patches.rve", f_dex.read())

    shutil.copyfile(tmp_mpp, MPP_PATH)
    patches_ver_path = os.path.join(BASE_DIR, "patches/patches-1.3.5.mpp")
    shutil.copyfile(tmp_mpp, patches_ver_path)
    
    # Also copy to bin/main for consistency
    bin_rve = os.path.join(BASE_DIR, "pixelboard-patches/patches/bin/main/extensions/pixelboard-patches.rve")
    os.makedirs(os.path.dirname(bin_rve), exist_ok=True)
    shutil.copyfile(built_dex, bin_rve)

    print(f"🎉 Updated PixelBoard.mpp ({os.path.getsize(MPP_PATH):,} bytes) with new Wiskey extension DEX!")

if __name__ == "__main__":
    main()
