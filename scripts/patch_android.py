"""Pasang bagian khusus Split Bill ke proyek Android hasil `npx cap add android`.
Dijalankan otomatis oleh GitHub Actions (lihat .github/workflows/build-apk.yml)."""
import json, os, re, shutil, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APP = os.path.join(ROOT, "android", "app")
PKG_DIR = os.path.join(APP, "src", "main", "java", "io", "github", "iiddon", "splitbill")

def read(p):
    with open(p, encoding="utf-8") as f:
        return f.read()

def write(p, s):
    with open(p, "w", encoding="utf-8") as f:
        f.write(s)

if not os.path.isdir(APP):
    sys.exit("Folder android/app belum ada. Jalankan `npx cap add android` dulu.")

# 1. Kode Java (plugin + MainActivity)
os.makedirs(PKG_DIR, exist_ok=True)
for name in ("MainActivity.java", "SplitBillPlugin.java"):
    shutil.copy(os.path.join(ROOT, "android-src", "java", name), os.path.join(PKG_DIR, name))

# 2. Lokasi file yang boleh dibagikan ke WhatsApp
xml_dir = os.path.join(APP, "src", "main", "res", "xml")
os.makedirs(xml_dir, exist_ok=True)
shutil.copy(os.path.join(ROOT, "android-src", "res", "xml", "file_paths.xml"), os.path.join(xml_dir, "file_paths.xml"))

# 3. Izin dan daftar aplikasi WhatsApp yang boleh dicek
man_p = os.path.join(APP, "src", "main", "AndroidManifest.xml")
man = read(man_p)
perms = [
    "android.permission.READ_CONTACTS",
    "android.permission.CAMERA",
    "android.permission.ACCESS_NETWORK_STATE",
]
add = "".join(f'    <uses-permission android:name="{p}" />\n' for p in perms if p not in man)
queries = """    <queries>
        <package android:name="com.whatsapp" />
        <package android:name="com.whatsapp.w4b" />
        <intent>
            <action android:name="android.intent.action.SEND" />
            <data android:mimeType="image/*" />
        </intent>
    </queries>
"""
if "<queries>" not in man:
    add += queries
man = man.replace("<application", add + "\n    <application", 1)
write(man_p, man)

# 4. Versi, tanda tangan (signing) dan lint
pkg = json.loads(read(os.path.join(ROOT, "package.json")))
version = pkg["version"]
build = int(os.environ.get("BUILD_NUMBER", "1"))
g_p = os.path.join(APP, "build.gradle")
g = read(g_p)
g = re.sub(r"versionCode\s+\d+", f"versionCode {build}", g, count=1)
g = re.sub(r'versionName\s+"[^"]*"', f'versionName "{version}"', g, count=1)
signing = """
    signingConfigs {
        release {
            storeFile file("../../signing/splitbill.p12")
            storeType "pkcs12"
            storePassword System.getenv("KEYSTORE_PASSWORD")
            keyAlias "splitbill"
            keyPassword System.getenv("KEYSTORE_PASSWORD")
        }
    }
    lint {
        checkReleaseBuilds false
        abortOnError false
    }
"""
if "signingConfigs" not in g:
    g = g.replace("    buildTypes {", signing + "    buildTypes {", 1)
    g = re.sub(r"(buildTypes\s*\{\s*release\s*\{)", r"\1\n            signingConfig signingConfigs.release", g, count=1)
write(g_p, g)

print(f"Split Bill Android siap: versi {version} (build {build})")
