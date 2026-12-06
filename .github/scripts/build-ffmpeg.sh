#!/bin/bash
# Builds Media3's FFmpeg audio decoder (Apache-2.0) with FFmpeg as LGPL only:
# no --enable-gpl / --enable-nonfree, so nothing GPL ends up in the app.
set -eu
MEDIA3_TAG="$1"     # e.g. 1.12.0-rc01
OUT="$2"            # where to put the .aar
WORK="$RUNNER_TEMP/media3"
DECODERS=(vorbis opus flac alac pcm_mulaw pcm_alaw mp3 amrnb amrwb aac ac3 eac3 dca mlp truehd)

git clone -q --depth 1 -b "$MEDIA3_TAG" https://github.com/androidx/media "$WORK"
MODULE="$WORK/libraries/decoder_ffmpeg/src/main"
git clone -q --depth 1 -b release/6.0 https://github.com/FFmpeg/FFmpeg "$MODULE/jni/ffmpeg"

NDK="${ANDROID_NDK_LATEST_HOME:-$ANDROID_NDK_HOME}"
echo "NDK: $NDK"
cd "$MODULE/jni"
chmod +x build_ffmpeg.sh
./build_ffmpeg.sh "$MODULE" "$NDK" linux-x86_64 24 "${DECODERS[@]}"

# safety check: the FFmpeg build must not be GPL
if grep -q "CONFIG_GPL 1" "$MODULE/jni/ffmpeg/config.h" 2>/dev/null; then
  echo "FFmpeg was configured as GPL, stopping"; exit 1
fi

cd "$WORK"
chmod +x gradlew
./gradlew :lib-decoder-ffmpeg:assembleRelease --console=plain
AAR=$(find "$WORK" -name "lib-decoder-ffmpeg-release.aar" | head -1)
echo "AAR: $AAR"
[ -n "$AAR" ] || { echo "no aar built"; exit 1; }
unzip -l "$AAR" | grep "\.so" || { echo "aar has no native libraries"; exit 1; }
mkdir -p "$(dirname "$OUT")"
cp "$AAR" "$OUT"
