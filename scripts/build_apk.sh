#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
APP_DIR="$ROOT_DIR/app/src/main"
BUILD_DIR="$ROOT_DIR/build_native_apk"
LIBS_DIR="$ROOT_DIR/.build_libs"
DIST_DIR="$ROOT_DIR/dist"
KEYSTORE_DIR="$ROOT_DIR/.keystore"

ANDROID_JAR="$LIBS_DIR/android.jar"
XPOSED_JAR="$LIBS_DIR/xposed-api-82.jar"
APK_OUT="$DIST_DIR/EndfieldFPSUnlocker-v1.0.3.apk"

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/obj" "$BUILD_DIR/lib/arm64-v8a" "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$DIST_DIR" "$KEYSTORE_DIR"

if [ ! -f "$ANDROID_JAR" ] || [ ! -f "$XPOSED_JAR" ]; then
    echo "ERROR: Missing $ANDROID_JAR or $XPOSED_JAR"
    exit 1
fi

echo "==> [1/6] Compiling native library libendfield_fps.so (arm64-v8a)..."
if [ -z "${JAVA_HOME:-}" ]; then
    for jvm_dir in \
        "$PREFIX/lib/jvm/java-21-openjdk" \
        "$PREFIX/lib/jvm/java-17-openjdk"; do
        if [ -x "$jvm_dir/bin/javac" ]; then
            export JAVA_HOME="$jvm_dir"
            break
        fi
    done
fi
JAVAC_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
KEYTOOL_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}keytool"
if [ -n "${JAVA_HOME:-}" ] && [ -d "$JAVA_HOME/bin" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi

JNI_INC=""
for candidate in \
    "${JAVA_HOME:-}/include" \
    "$PREFIX/lib/jvm/java-21-openjdk/include" \
    "$PREFIX/lib/jvm/java-17-openjdk/include" \
    "$PREFIX/include"; do
    if [ -f "$candidate/jni.h" ]; then
        JNI_INC="$candidate"
        break
    fi
done
if [ -z "$JNI_INC" ]; then
    echo "ERROR: Could not locate jni.h"
    exit 1
fi

JNI_LINUX_INC=""
if [ -d "$JNI_INC/linux" ]; then
    JNI_LINUX_INC="-I$JNI_INC/linux"
fi

C_FLAGS=(
    --target=aarch64-linux-android28
    -std=c17 -O2 -fPIC -fvisibility=hidden
    -march=armv8-a
    -ffunction-sections -fdata-sections
    "-I$APP_DIR/cpp"
    "-I$APP_DIR/cpp/third/xdl"
)

CXX_FLAGS=(
    --target=aarch64-linux-android28
    -std=c++17 -O2 -fPIC -fvisibility=hidden
    -fno-exceptions -fno-rtti
    -march=armv8-a
    -ffunction-sections -fdata-sections
    "-I$APP_DIR/cpp"
    "-I$APP_DIR/cpp/third/xdl"
    "-I$JNI_INC"
)
if [ -n "$JNI_LINUX_INC" ]; then
    CXX_FLAGS+=("$JNI_LINUX_INC")
fi

for cfile in "$APP_DIR/cpp/third/xdl"/*.c; do
    base="$(basename "$cfile" .c)"
    clang "${C_FLAGS[@]}" -c "$cfile" -o "$BUILD_DIR/obj/${base}.o"
done

for cppfile in "$APP_DIR/cpp/unity_engine.cpp" "$APP_DIR/cpp/fps_unlocker.cpp" "$APP_DIR/cpp/jni_entry.cpp"; do
    base="$(basename "$cppfile" .cpp)"
    clang++ "${CXX_FLAGS[@]}" -c "$cppfile" -o "$BUILD_DIR/obj/${base}.o"
done

# Link without dynamic libc++_shared.so so the .so only depends on standard Android system libs (libc, libm, libdl, liblog)
clang++ --target=aarch64-linux-android28 -shared \
    -nostdlib++ \
    -Wl,--gc-sections \
    -Wl,-z,max-page-size=16384 \
    -Wl,-soname,libendfield_fps.so \
    "$BUILD_DIR/obj"/*.o \
    -llog -ldl -lm \
    -o "$BUILD_DIR/lib/arm64-v8a/libendfield_fps.so"

if command -v llvm-strip >/dev/null 2>&1; then
    llvm-strip --strip-unneeded "$BUILD_DIR/lib/arm64-v8a/libendfield_fps.so"
elif command -v strip >/dev/null 2>&1; then
    strip --strip-unneeded "$BUILD_DIR/lib/arm64-v8a/libendfield_fps.so"
fi

echo "==> Verifying DT_NEEDED of libendfield_fps.so..."
if command -v llvm-readelf >/dev/null 2>&1; then
    llvm-readelf -d "$BUILD_DIR/lib/arm64-v8a/libendfield_fps.so" | grep -E "NEEDED|RUNPATH|RPATH|SONAME" || true
fi

echo "==> [2/6] Compiling Android resources with aapt2..."
aapt2 compile --dir "$APP_DIR/res" -o "$BUILD_DIR/res.zip"
aapt2 link \
    -o "$BUILD_DIR/base.apk" \
    --manifest "$APP_DIR/AndroidManifest.xml" \
    -I "$ANDROID_JAR" \
    -A "$APP_DIR/assets" \
    --java "$BUILD_DIR/gen" \
    --min-sdk-version 28 \
    --target-sdk-version 35 \
    --version-code 4 \
    --version-name 1.0.3 \
    "$BUILD_DIR/res.zip"

echo "==> [3/6] Compiling Java sources with javac..."
JAVA_FILES=()
while IFS= read -r -d '' f; do
    JAVA_FILES+=("$f")
done < <(find "$BUILD_DIR/gen" "$APP_DIR/java" -name '*.java' -print0)

"$JAVAC_BIN" \
    --release 11 \
    -encoding UTF-8 \
    -cp "$ANDROID_JAR:$XPOSED_JAR" \
    -d "$BUILD_DIR/classes" \
    "${JAVA_FILES[@]}"

echo "==> [4/6] Converting bytecode to DEX with d8..."
CLASS_FILES=()
while IFS= read -r -d '' f; do
    CLASS_FILES+=("$f")
done < <(find "$BUILD_DIR/classes" -name '*.class' -print0)

d8 \
    --release \
    --min-api 28 \
    --lib "$ANDROID_JAR" \
    --classpath "$XPOSED_JAR" \
    --output "$BUILD_DIR/dex" \
    "${CLASS_FILES[@]}"

echo "==> [5/6] Packaging & page-aligning APK (4B resources.arsc / 16KB .so)..."
python - "$BUILD_DIR/base.apk" "$BUILD_DIR/dex/classes.dex" "$BUILD_DIR/lib/arm64-v8a/libendfield_fps.so" "$BUILD_DIR/aligned.apk" <<'PYEOF'
import struct, sys, zlib, zipfile

base_apk, dex_path, so_path, out_apk = sys.argv[1:5]

entries = []
with zipfile.ZipFile(base_apk, "r") as zin:
    for info in zin.infolist():
        data = zin.read(info.filename)
        # Keep resources.arsc uncompressed and 4-byte aligned (required for Android 11+ targetSdk>=30)
        compress = info.compress_type
        align = 1
        if info.filename == "resources.arsc":
            compress = zipfile.ZIP_STORED
            align = 4
        entries.append((info.filename, data, compress, align))

with open(dex_path, "rb") as f:
    entries.append(("classes.dex", f.read(), zipfile.ZIP_DEFLATED, 1))

with open(so_path, "rb") as f:
    # Uncompressed + 16384-byte aligned for Android 15/16 16KB page compatibility
    entries.append(("lib/arm64-v8a/libendfield_fps.so", f.read(), zipfile.ZIP_STORED, 16384))

def write_aligned_zip(path, items):
    central_dir = bytearray()
    with open(path, "wb") as out:
        for name, raw, comp_type, align in items:
            name_bytes = name.encode("utf-8")
            crc = zlib.crc32(raw) & 0xFFFFFFFF
            if comp_type == zipfile.ZIP_DEFLATED:
                compressor = zlib.compressobj(9, zlib.DEFLATED, -15)
                payload = compressor.compress(raw) + compressor.flush()
            else:
                payload = raw

            offset = out.tell()
            extra = b""
            if comp_type == zipfile.ZIP_STORED and align > 1:
                header_end = offset + 30 + len(name_bytes)
                rem = header_end % align
                if rem != 0:
                    pad_len = align - rem
                    extra = b"\x00" * pad_len

            local_hdr = struct.pack(
                "<IHHHHHIIIHH",
                0x04034B50, 20, 0, comp_type, 0, 0,
                crc, len(payload), len(raw), len(name_bytes), len(extra)
            )
            out.write(local_hdr)
            out.write(name_bytes)
            out.write(extra)
            out.write(payload)

            cd_hdr = struct.pack(
                "<IHHHHHHIIIHHHHHII",
                0x02014B50, 20, 20, 0, comp_type, 0, 0,
                crc, len(payload), len(raw), len(name_bytes), 0, 0, 0, 0, 0, offset
            )
            central_dir.extend(cd_hdr)
            central_dir.extend(name_bytes)

        cd_offset = out.tell()
        out.write(central_dir)
        eocd = struct.pack(
            "<IHHHHIIH",
            0x06054B50, 0, 0, len(items), len(items), len(central_dir), cd_offset, 0
        )
        out.write(eocd)

write_aligned_zip(out_apk, entries)
PYEOF

echo "==> [6/6] Signing APK with apksigner (v1 + v2 + v3)..."
KEYSTORE="$KEYSTORE_DIR/endfield-release.jks"
if [ -f "$KEYSTORE_DIR/keystore.properties" ]; then
    # shellcheck disable=SC1091
    source "$KEYSTORE_DIR/keystore.properties"
fi
export SIGNING_KEY_ALIAS="${SIGNING_KEY_ALIAS:-endfield}"
export SIGNING_STORE_PASSWORD="${SIGNING_STORE_PASSWORD:-endfield123}"
export SIGNING_KEY_PASSWORD="${SIGNING_KEY_PASSWORD:-$SIGNING_STORE_PASSWORD}"

if [ ! -f "$KEYSTORE" ]; then
    "$KEYTOOL_BIN" -genkeypair \
        -storetype PKCS12 \
        -keystore "$KEYSTORE" \
        -storepass "$SIGNING_STORE_PASSWORD" \
        -keypass "$SIGNING_KEY_PASSWORD" \
        -alias "$SIGNING_KEY_ALIAS" \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -dname "CN=EndfieldFPSUnlocker, OU=LSPosed, O=Community, L=Local, ST=Local, C=CN"
fi

apksigner sign \
    --min-sdk-version 24 \
    --ks "$KEYSTORE" \
    --ks-key-alias "$SIGNING_KEY_ALIAS" \
    --ks-pass env:SIGNING_STORE_PASSWORD \
    --key-pass env:SIGNING_KEY_PASSWORD \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$APK_OUT" \
    "$BUILD_DIR/aligned.apk"

apksigner verify --verbose --print-certs "$APK_OUT"
ls -lh "$APK_OUT"
echo "==> Build succeeded: $APK_OUT"
