#!/usr/bin/env python3
"""
ObjectOS manual APK builder (no Gradle daemon required).

Why: some sandboxes/CI block Gradle's daemon sockets or proxy tunnelling.
This script does what AGP would do for this app:
  1. downloads the pinned AAR/JAR dependencies (ML Kit OCR + AndroidX Core)
  2. merges library AndroidManifest entries (providers/services/meta-data)
  3. aapt2 compile+link resources (with --extra-packages for library R classes)
  4. javac app sources, d8 everything to dex (native multidex, minSdk 26)
  5. packages assets + native .so (arm64-v8a, armeabi-v7a), zipalign, apksigner

Usage:
  JAVA_HOME=... ANDROID_HOME=... python3 tools/build_apk.py [--out objectos.apk]
Env: KEYSTORE, KS_PASS, KEY_PASS, KEY_ALIAS (KEYSTORE defaults to ./key.keystore; KS_PASS required, never hardcode it)
"""
import os, re, shutil, subprocess, sys, urllib.request, zipfile
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def materialize_artwork():
    """Decode committed base64 artwork into drawable-nodpi (keeps repo text-only
    so it can be uploaded through text-based tooling; WebP files are generated)."""
    import base64 as _b64
    src = os.path.join(ROOT, "assets", "base64")
    dst = os.path.join(ROOT, "app", "src", "main", "res", "drawable-nodpi")
    if not os.path.isdir(src):
        return
    os.makedirs(dst, exist_ok=True)
    for name in sorted(os.listdir(src)):
        if name.endswith(".b64"):
            out = os.path.join(dst, name[:-4])
            with open(os.path.join(src, name), "rb") as fh:
                data = _b64.b64decode(fh.read())
            with open(out, "wb") as fh:
                fh.write(data)

CACHE = os.path.expanduser("~/.cache/objectos-deps")
BUILD = os.path.join(ROOT, "build-manual")
GOOGLE = "https://dl.google.com/dl/android/maven2"
CENTRAL = "https://repo.maven.apache.org/maven2"

# Pinned dependency closure of com.google.mlkit:text-recognition:16.0.1
# (resolved from POMs 2026-12-22; google repo unless noted)
DEPS = """
androidx.activity:activity:1.6.0
androidx.activity:activity-ktx:1.6.0
androidx.annotation:annotation:1.0.0
androidx.appcompat:appcompat:1.6.1
androidx.appcompat:appcompat-resources:1.6.1
androidx.arch.core:core-common:2.0.0
androidx.arch.core:core-runtime:2.0.0
androidx.asynclayoutinflater:asynclayoutinflater:1.0.0
androidx.collection:collection:1.0.0
androidx.coordinatorlayout:coordinatorlayout:1.0.0
androidx.core:core:1.2.0
androidx.core:core-ktx:1.1.0
androidx.cursoradapter:cursoradapter:1.0.0
androidx.customview:customview:1.0.0
androidx.documentfile:documentfile:1.0.0
androidx.drawerlayout:drawerlayout:1.0.0
androidx.emoji2:emoji2:1.2.0
androidx.emoji2:emoji2-views-helper:1.2.0
androidx.exifinterface:exifinterface:1.0.0
androidx.fragment:fragment:1.0.0
androidx.interpolator:interpolator:1.0.0
androidx.legacy:legacy-support-core-ui:1.0.0
androidx.legacy:legacy-support-core-utils:1.0.0
androidx.lifecycle:lifecycle-common:2.0.0
androidx.lifecycle:lifecycle-livedata:2.0.0
androidx.lifecycle:lifecycle-livedata-core:2.0.0
androidx.lifecycle:lifecycle-process:2.4.1
androidx.lifecycle:lifecycle-runtime:2.0.0
androidx.lifecycle:lifecycle-runtime-ktx:2.5.1
androidx.lifecycle:lifecycle-viewmodel:2.0.0
androidx.lifecycle:lifecycle-viewmodel-ktx:2.5.1
androidx.lifecycle:lifecycle-viewmodel-savedstate:2.5.1
androidx.loader:loader:1.0.0
androidx.localbroadcastmanager:localbroadcastmanager:1.0.0
androidx.print:print:1.0.0
androidx.resourceinspection:resourceinspection-annotation:1.0.1
androidx.savedstate:savedstate:1.2.0
androidx.savedstate:savedstate-ktx:1.2.0
androidx.slidingpanelayout:slidingpanelayout:1.0.0
androidx.startup:startup-runtime:1.1.1
androidx.swiperefreshlayout:swiperefreshlayout:1.0.0
androidx.tracing:tracing:1.0.0
androidx.vectordrawable:vectordrawable:1.1.0
androidx.vectordrawable:vectordrawable-animated:1.1.0
androidx.versionedparcelable:versionedparcelable:1.1.0
androidx.viewpager:viewpager:1.0.0
com.google.android.datatransport:transport-api:2.2.1
com.google.android.datatransport:transport-backend-cct:2.3.3
com.google.android.datatransport:transport-runtime:2.2.5
com.google.android.gms:play-services-base:18.5.0
com.google.android.gms:play-services-basement:18.4.0
com.google.android.gms:play-services-mlkit-text-recognition:19.0.1
com.google.android.gms:play-services-mlkit-text-recognition-common:19.1.0
com.google.android.gms:play-services-tasks:18.2.0
com.google.android.odml:image:1.0.0-beta1
com.google.firebase:firebase-annotations:16.0.0
com.google.firebase:firebase-components:16.1.0
com.google.firebase:firebase-encoders:16.1.0
com.google.firebase:firebase-encoders-json:17.1.0
com.google.mlkit:common:18.11.0
com.google.mlkit:text-recognition:16.0.1
com.google.mlkit:text-recognition-bundled-common:17.0.0
com.google.mlkit:vision-common:17.3.0
com.google.mlkit:vision-interfaces:16.3.0
""".strip().splitlines()
CENTRAL_DEPS = """
javax.inject:javax.inject:1
org.jetbrains.kotlin:kotlin-stdlib:1.9.24
org.jetbrains.kotlinx:kotlinx-coroutines-android:1.6.1
org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.6.1
org.jetbrains:annotations:13.0
""".strip().splitlines()

ANDROID_NS = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", ANDROID_NS)

def run(cmd, **kw):
    shown, skip = [], False
    for c in cmd:
        if skip: shown.append("***"); skip = False; continue
        if c in ("-storepass", "-keypass", "--ks-pass", "--key-pass"): shown.append(c); skip = True; continue
        shown.append("pass:***" if c.startswith("pass:") else c)
    print("+", " ".join(shown))
    subprocess.run(cmd, check=True, **kw)

def fetch(url, dest):
    if os.path.exists(dest) and os.path.getsize(dest) > 0:
        if dest.endswith((".jar", ".aar")) and not zipfile.is_zipfile(dest):
            os.remove(dest)
        else:
            return
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    # curl handles proxies/CA reliably in restricted sandboxes where
    # urllib/Java HTTPS may truncate or fail TLS.
    subprocess.run(["curl", "-fsSL", "--retry", "3", "-o", dest + ".tmp", url],
                   check=True, capture_output=True, timeout=180)
    if dest.endswith((".jar", ".aar")) and not zipfile.is_zipfile(dest + ".tmp"):
        os.remove(dest + ".tmp")
        raise IOError(f"invalid zip {url}")
    os.rename(dest + ".tmp", dest)

def download_deps():
    files = []
    for repo, deps in ((GOOGLE, DEPS), (CENTRAL, CENTRAL_DEPS)):
        for dep in deps:
            g, a, v = dep.split(":")
            path = f"{g.replace('.', '/')}/{a}/{v}/{a}-{v}"
            got = None
            for ext in ("aar", "jar"):
                dest = os.path.join(CACHE, f"{a}-{v}.{ext}")
                try:
                    fetch(f"{repo}/{path}.{ext}", dest)
                    got = dest
                    break
                except Exception:
                    if os.path.exists(dest + ".tmp"):
                        os.remove(dest + ".tmp")
            if not got:
                raise SystemExit(f"FAILED to download {dep}")
            files.append(got)
    print(f"dependencies: {len(files)} artifacts")
    return files


def clean_res_dirs(res_dirs, build_dir):
    """AGP-style resource overlay: first definition of a resource wins.
    Removes duplicate values entries and duplicate files from later dirs."""
    seen_values, seen_files, cleaned = set(), set(), []
    for i, res in enumerate(res_dirs):
        dest = os.path.join(build_dir, f"res-clean-{i}")
        if os.path.isdir(dest):
            shutil.rmtree(dest)
        shutil.copytree(res, dest)
        for dirpath, _, filenames in os.walk(dest):
            for f in filenames:
                full = os.path.join(dirpath, f)
                rel = os.path.relpath(full, dest)
                config_dir = rel.split(os.sep)[0]
                if config_dir.startswith("values") and f.endswith(".xml"):
                    try:
                        tree = ET.parse(full)
                    except ET.ParseError:
                        continue
                    root = tree.getroot()
                    changed = False
                    for child in list(root):
                        name = child.get("name")
                        if not name:
                            continue
                        key = (config_dir, child.tag, name)
                        if key in seen_values:
                            root.remove(child); changed = True
                        else:
                            seen_values.add(key)
                    if changed:
                        tree.write(full, encoding="utf-8", xml_declaration=True)
                else:
                    if rel in seen_files:
                        os.remove(full)
                    else:
                        seen_files.add(rel)
        cleaned.append(dest)
    return cleaned

def main():
    materialize_artwork()
    out_apk = os.path.abspath(sys.argv[sys.argv.index("--out") + 1]) if "--out" in sys.argv \
        else os.path.join(ROOT, "objectos.apk")
    java_home = os.environ.get("JAVA_HOME") or os.path.expanduser("~/workspace/android-toolchain/jdk21")
    sdk = os.environ.get("ANDROID_HOME") or os.path.expanduser("~/workspace/android-toolchain/sdk")
    bt = os.path.join(sdk, "build-tools", "36.0.0")
    android_jar = os.path.join(sdk, "platforms", "android-34", "android.jar")
    javac = os.path.join(java_home, "bin", "javac")
    os.environ["PATH"] = os.path.join(java_home, "bin") + os.pathsep + os.environ.get("PATH", "")

    deps = download_deps()
    if os.path.isdir(BUILD):
        shutil.rmtree(BUILD)
    os.makedirs(BUILD)

    jars, res_dirs, packages = [], [], []
    manifest_children, permissions = [], set()
    assets_dir = os.path.join(BUILD, "assets")
    lib_dir = os.path.join(BUILD, "lib")
    os.makedirs(assets_dir); os.makedirs(lib_dir)

    for dep_file in deps:
        name = os.path.splitext(os.path.basename(dep_file))[0]
        if dep_file.endswith(".jar"):
            jars.append(dep_file)
            continue
        extract = os.path.join(BUILD, "aar", name)
        with zipfile.ZipFile(dep_file) as z:
            z.extractall(extract)
        if os.path.exists(os.path.join(extract, "classes.jar")):
            jars.append(os.path.join(extract, "classes.jar"))
        # nested jars in libs/
        libs = os.path.join(extract, "libs")
        if os.path.isdir(libs):
            for f in os.listdir(libs):
                if f.endswith(".jar"):
                    jars.append(os.path.join(libs, f))
        res = os.path.join(extract, "res")
        if os.path.isdir(res) and os.listdir(res):
            res_dirs.append(res)
        assets = os.path.join(extract, "assets")
        if os.path.isdir(assets):
            shutil.copytree(assets, assets_dir, dirs_exist_ok=True)
        for abi in ("arm64-v8a", "armeabi-v7a"):
            jni = os.path.join(extract, "jni", abi)
            if os.path.isdir(jni):
                dest = os.path.join(lib_dir, abi)
                os.makedirs(dest, exist_ok=True)
                for f in os.listdir(jni):
                    if f.endswith(".so"):
                        shutil.copy(os.path.join(jni, f), os.path.join(dest, f))
        mf = os.path.join(extract, "AndroidManifest.xml")
        if os.path.exists(mf):
            try:
                root = ET.parse(mf).getroot()
            except ET.ParseError:
                continue
            pkg = root.get("package")
            if pkg and pkg not in packages:
                packages.append(pkg)
            for perm in root.findall("uses-permission"):
                n = perm.get(f"{{{ANDROID_NS}}}name")
                if n:
                    permissions.add(n)
            app = root.find("application")
            if app is not None:
                for child in app:
                    manifest_children.append((pkg, child))

    # ---- merged manifest ----
    app_manifest = os.path.join(ROOT, "app/src/main/AndroidManifest.xml")
    tree = ET.parse(app_manifest)
    root = tree.getroot()
    existing_perms = {p.get(f"{{{ANDROID_NS}}}name") for p in root.findall("uses-permission")}
    # Enforce local-first: bundled OCR needs no network. Strip library
    # INTERNET / ACCESS_NETWORK_STATE so the app cannot phone home.
    permissions -= {"android.permission.INTERNET",
                    "android.permission.ACCESS_NETWORK_STATE"}
    for perm in sorted(permissions - existing_perms):
        el = ET.Element("uses-permission", {f"{{{ANDROID_NS}}}name": perm})
        root.insert(0, el)
    app_el = root.find("application")
    seen = set()
    for pkg, child in manifest_children:
        tag = child.tag.split("}")[-1]
        cname = child.get(f"{{{ANDROID_NS}}}name") or ""
        if cname.startswith(".") and pkg:
            cname = pkg + cname
            child.set(f"{{{ANDROID_NS}}}name", cname)
        key = (tag, cname, child.get(f"{{{ANDROID_NS}}}authorities") or "")
        if key in seen or tag == "activity" and "MainActivity" in cname:
            continue
        seen.add(key)
        # strip android:exported duplicates are fine; drop tools attrs
        for attr in list(child.attrib):
            if "tools" in attr:
                del child.attrib[attr]
        app_el.append(child)
    merged_manifest = os.path.join(BUILD, "AndroidManifest.xml")
    tree.write(merged_manifest, encoding="utf-8", xml_declaration=True)
    print(f"manifest: {len(seen)} library components merged, packages={len(packages)}")

    # ---- resources ----
    res_zips = []
    app_res = os.path.join(ROOT, "app/src/main/res")
    for i, res in enumerate(clean_res_dirs([app_res] + res_dirs, BUILD)):
        z = os.path.join(BUILD, f"res-{i}.zip")
        run([os.path.join(bt, "aapt2"), "compile", "--dir", res, "-o", z])
        res_zips.append(z)
    gen_dir = os.path.join(BUILD, "gen")
    os.makedirs(gen_dir)
    base_apk = os.path.join(BUILD, "base.apk")
    extra = ":".join(p for p in packages if p != "com.bilel.objectos")
    run([os.path.join(bt, "aapt2"), "link", "-o", base_apk, "-I", android_jar,
         "--manifest", merged_manifest, "--min-sdk-version", "26",
         "--target-sdk-version", "34", "--version-code", "4",
         "--version-name", "0.3.0", "--java", gen_dir,
         "--extra-packages", extra, "--auto-add-overlay"] + res_zips)

    # ---- compile ----
    classes = os.path.join(BUILD, "classes")
    os.makedirs(classes)
    sources = []
    for base in (os.path.join(ROOT, "app/src/main/java"), gen_dir):
        for dirpath, _, filenames in os.walk(base):
            sources += [os.path.join(dirpath, f) for f in filenames if f.endswith(".java")]
    cp = ":".join([android_jar] + jars)
    run([javac, "--release", "11", "-cp", cp, "-d", classes] + sources)

    # ---- dex ----
    dex_dir = os.path.join(BUILD, "dex")
    os.makedirs(dex_dir)
    app_jar = os.path.join(BUILD, "app-classes.jar")
    with zipfile.ZipFile(app_jar, "w") as z:
        for dirpath, _, filenames in os.walk(classes):
            for f in filenames:
                full = os.path.join(dirpath, f)
                z.write(full, os.path.relpath(full, classes))
    run([os.path.join(bt, "d8"), "--lib", android_jar, "--min-api", "26",
         "--output", dex_dir, app_jar] + jars)

    # ---- package ----
    unsigned = os.path.join(BUILD, "unsigned.apk")
    shutil.copy(base_apk, unsigned)
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as z:
        for f in sorted(os.listdir(dex_dir)):
            if f.endswith(".dex"):
                z.write(os.path.join(dex_dir, f), f)
        for dirpath, _, filenames in os.walk(assets_dir):
            for f in filenames:
                full = os.path.join(dirpath, f)
                z.write(full, "assets/" + os.path.relpath(full, assets_dir))
    # native libs stored uncompressed for direct mmap
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_STORED) as z:
        for abi in os.listdir(lib_dir):
            for f in os.listdir(os.path.join(lib_dir, abi)):
                z.write(os.path.join(lib_dir, abi, f), f"lib/{abi}/{f}")
    aligned = os.path.join(BUILD, "aligned.apk")
    run([os.path.join(bt, "zipalign"), "-f", "-p", "4", unsigned, aligned])

    keystore = os.environ.get("KEYSTORE", os.path.join(ROOT, "key.keystore"))
    if not os.path.exists(keystore):
        run([os.path.join(java_home, "bin", "keytool"), "-genkeypair", "-keystore", keystore,
             "-alias", os.environ.get("KEY_ALIAS", "bilel"), "-keyalg", "RSA", "-keysize", "2048",
             "-validity", "10000", "-storepass", os.environ["KS_PASS"],
             "-keypass", os.environ.get("KEY_PASS", os.environ["KS_PASS"]),
             "-dname", "CN=Bilel Jammazi"])
    run([os.path.join(bt, "apksigner"), "sign", "--ks", keystore,
         "--ks-pass", "pass:" + os.environ["KS_PASS"],
         "--key-pass", "pass:" + os.environ.get("KEY_PASS", os.environ["KS_PASS"]),
         "--out", out_apk, aligned])
    run([os.path.join(bt, "apksigner"), "verify", "--verbose", out_apk])
    print(f"\nAPK: {out_apk} ({os.path.getsize(out_apk)/1e6:.1f} MB)")

if __name__ == "__main__":
    main()
