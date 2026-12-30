# -*- coding: utf-8 -*-
"""Build the WHOOP-zh LSPosed module APK without Gradle (aapt2 + javac + d8 + apksigner).

Requirements:
  * Python 3.8+
  * JDK 17 with JAVA_HOME set
  * Android SDK with build-tools 37.0.0 and platform android-36
    (ANDROID_HOME or ANDROID_SDK_ROOT; override versions with
     ANDROID_BUILD_TOOLS_VERSION and ANDROID_PLATFORM if needed)

Signing:
  * WHOOPZH_KS_PASS is required.
  * By default the keystore is module/keystore.jks (override with WHOOPZH_KS_FILE).
    If it does not exist, a new local keystore is generated with WHOOPZH_KS_PASS.
  * Never commit a keystore or its password. The keystore path is gitignored.
  * Optional: WHOOPZH_KEY_ALIAS (default whoopzh), WHOOPZH_KS_DNAME.

The version name is read from module/AndroidManifest.xml.
"""
import os
import re
import shutil
import subprocess
import sys
import time
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MOD = os.path.join(ROOT, "module")
BUILD = os.path.join(MOD, "build")
OUT = os.path.join(ROOT, "out")


def executable(name):
    return name + ".exe" if os.name == "nt" else name


def fail(message):
    raise SystemExit(message)


# --- JDK -------------------------------------------------------------------
JAVA_HOME = os.environ.get("JAVA_HOME")
if not JAVA_HOME:
    javac_on_path = shutil.which("javac")
    if javac_on_path:
        JAVA_HOME = os.path.dirname(os.path.dirname(os.path.realpath(javac_on_path)))
if not JAVA_HOME or not os.path.isdir(JAVA_HOME):
    fail("JAVA_HOME is not set or not a directory. Install JDK 17 and set JAVA_HOME.")
JAVA = os.path.join(JAVA_HOME, "bin", executable("java"))
JAVAC = os.path.join(JAVA_HOME, "bin", executable("javac"))
KEYTOOL = os.path.join(JAVA_HOME, "bin", executable("keytool"))
for tool in (JAVA, JAVAC, KEYTOOL):
    if not os.path.exists(tool):
        fail("Missing JDK tool: " + tool)

# --- Android SDK -----------------------------------------------------------
ANDROID_SDK = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
if not ANDROID_SDK or not os.path.isdir(ANDROID_SDK):
    fail("ANDROID_HOME/ANDROID_SDK_ROOT is not set or not a directory.")
BT_VERSION = os.environ.get("ANDROID_BUILD_TOOLS_VERSION", "37.0.0")
ANDROID_PLATFORM = os.environ.get("ANDROID_PLATFORM", "android-36")
BT = os.path.join(ANDROID_SDK, "build-tools", BT_VERSION)
ANDROID_JAR = os.path.join(ANDROID_SDK, "platforms", ANDROID_PLATFORM, "android.jar")
AAPT2 = os.path.join(BT, executable("aapt2"))
ZIPALIGN = os.path.join(BT, executable("zipalign"))
D8_JAR = os.path.join(BT, "lib", "d8.jar")
APKSIGNER_JAR = os.path.join(BT, "lib", "apksigner.jar")
for tool in (AAPT2, ZIPALIGN, D8_JAR, APKSIGNER_JAR, ANDROID_JAR):
    if not os.path.exists(tool):
        fail("Missing Android SDK component: " + tool)

# --- Signing ---------------------------------------------------------------
KS_PASS = os.environ.get("WHOOPZH_KS_PASS")
if not KS_PASS:
    fail("WHOOPZH_KS_PASS is required. Set it to the password for your local signing keystore.")
KS = os.environ.get("WHOOPZH_KS_FILE") or os.path.join(MOD, "keystore.jks")
ALIAS = os.environ.get("WHOOPZH_KEY_ALIAS", "whoopzh")
KS_DNAME = os.environ.get(
    "WHOOPZH_KS_DNAME",
    "CN=WhoopZH Module, OU=Open Source, O=whoop-zh-lsposed, L=Local, ST=Local, C=CN",
)
if not os.path.isabs(KS):
    KS = os.path.join(ROOT, KS)

# --- Version ---------------------------------------------------------------
manifest_path = os.path.join(MOD, "AndroidManifest.xml")
manifest = open(manifest_path, encoding="utf-8").read()
match = re.search(r'android:versionName="([^"]+)"', manifest)
VERSION = match.group(1) if match else "dev"
OUT_APK = os.path.join(OUT, "WhoopZh-v%s.apk" % VERSION)

ENV = dict(os.environ)
ENV["JAVA_HOME"] = JAVA_HOME
ENV["PATH"] = os.path.join(JAVA_HOME, "bin") + os.pathsep + os.environ.get("PATH", "")

SECRET_ARG_MARKERS = ("pass:", "storepass", "keypass")


def redact(a):
    text = str(a)
    if any(marker in text for marker in SECRET_ARG_MARKERS):
        return "***"
    if text == KS_PASS:
        return "***"
    return text


def run(args, label, cwd=None, echo=True):
    if echo:
        print("== " + label)
        print("   " + " ".join('"%s"' % redact(a) if " " in redact(a) else redact(a) for a in args[:8])
              + (" ..." if len(args) > 8 else ""))
    t0 = time.time()
    r = subprocess.run(args, cwd=cwd, env=ENV, capture_output=True)
    out = r.stdout.decode("utf-8", "replace")
    err = r.stderr.decode("utf-8", "replace")
    if out.strip():
        print(out.strip()[-3000:])
    if err.strip():
        print(err.strip()[-4000:])
    print("   rc=%d (%.1fs)" % (r.returncode, time.time() - t0))
    if r.returncode != 0:
        fail("FAILED: " + label)
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    if os.path.isdir(BUILD):
        shutil.rmtree(BUILD)
    os.makedirs(BUILD)

    # 0) translations -> Java
    run([sys.executable, os.path.join(ROOT, "scripts", "gen_translation_data.py")],
        "generate translation data")

    # 1) resources
    res_zip = os.path.join(BUILD, "res.zip")
    run([AAPT2, "compile", "--dir", os.path.join(MOD, "res"), "-o", res_zip], "aapt2 compile")
    unsigned = os.path.join(BUILD, "unsigned-nodex.apk")
    run([AAPT2, "link", "-o", unsigned, "-I", ANDROID_JAR,
         "--manifest", manifest_path, "-A", os.path.join(MOD, "assets"), res_zip], "aapt2 link")

    # 2) Java
    classes_dir = os.path.join(BUILD, "classes")
    os.makedirs(classes_dir)
    sources = []
    for base in (os.path.join(MOD, "src"), os.path.join(MOD, "xposed-stubs"), os.path.join(MOD, "gen")):
        for dirpath, _, files in os.walk(base):
            for fn in files:
                if fn.endswith(".java"):
                    sources.append(os.path.join(dirpath, fn))
    argfile = os.path.join(BUILD, "sources.txt")
    with open(argfile, "w", encoding="utf-8") as f:
        for s in sources:
            f.write('"%s"\n' % s.replace("\\", "/"))
    run([JAVAC, "-encoding", "UTF-8", "-source", "11", "-target", "11", "-Xlint:-options",
         "-classpath", ANDROID_JAR, "-d", classes_dir, "@" + argfile], "javac (%d files)" % len(sources))

    # 3) classes.jar for d8
    classes_jar = os.path.join(BUILD, "classes.jar")
    with zipfile.ZipFile(classes_jar, "w", zipfile.ZIP_DEFLATED) as z:
        for dirpath, _, files in os.walk(classes_dir):
            for fn in files:
                if not fn.endswith(".class"):
                    continue
                full = os.path.join(dirpath, fn)
                rel = os.path.relpath(full, classes_dir).replace("\\", "/")
                # Compile-time Xposed stubs must never ship in the module dex; LSPosed provides
                # the real API at runtime.
                if rel.startswith("de/robv/android/xposed/"):
                    continue
                z.write(full, rel)

    # 4) dex
    dex_dir = os.path.join(BUILD, "dex")
    os.makedirs(dex_dir)
    run([JAVA, "-cp", D8_JAR, "com.android.tools.r8.D8", "--release", "--lib", ANDROID_JAR,
         "--min-api", "26", "--output", dex_dir, classes_jar], "d8")
    dex = os.path.join(dex_dir, "classes.dex")
    if not os.path.exists(dex):
        fail("classes.dex not produced")

    # 5) add dex into APK
    unsigned_dex = os.path.join(BUILD, "unsigned.apk")
    shutil.copyfile(unsigned, unsigned_dex)
    with zipfile.ZipFile(unsigned_dex, "a", zipfile.ZIP_DEFLATED) as z:
        z.write(dex, "classes.dex")

    # 6) zipalign
    aligned = os.path.join(BUILD, "aligned.apk")
    run([ZIPALIGN, "-f", "-p", "4", unsigned_dex, aligned], "zipalign")

    # 7) local keystore
    if not os.path.exists(KS):
        os.makedirs(os.path.dirname(KS), exist_ok=True)
        run([KEYTOOL, "-genkeypair", "-keystore", KS, "-alias", ALIAS, "-keyalg", "RSA",
             "-keysize", "2048", "-validity", "10000", "-storepass", KS_PASS, "-keypass", KS_PASS,
             "-dname", KS_DNAME], "keytool genkey")

    # 8) sign
    if os.path.exists(OUT_APK):
        os.remove(OUT_APK)
    run([JAVA, "-jar", APKSIGNER_JAR, "sign", "--ks", KS, "--ks-key-alias", ALIAS,
         "--ks-pass", "pass:" + KS_PASS, "--key-pass", "pass:" + KS_PASS,
         "--out", OUT_APK, aligned], "apksigner sign")
    run([JAVA, "-jar", APKSIGNER_JAR, "verify", "--print-certs", OUT_APK], "apksigner verify")
    print("BUILT:", OUT_APK, os.path.getsize(OUT_APK), "bytes")


if __name__ == "__main__":
    main()
