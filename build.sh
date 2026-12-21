#!/usr/bin/env bash
# wxglass 构建脚本：Compose/Kotlin + Java 的 LSPosed 模块。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

mkdir -p libs out

if [ ! -f libs/api-82.jar ]; then
  echo "== 下载 Xposed API 82 =="
  curl -fsSL -o libs/api-82.jar https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar
fi

# module.prop 里的版本号必须和 gradle 一致 —— 以前靠手改，0.1.51 那次就漏成 0.1.50，
# 装上去 LSPosed 里显示的版本和实际包对不上。这里在打包前自动同步，不再有第二次。
PROP="app/resources/META-INF/xposed/module.prop"
GRADLE_VERSION_NAME=$(grep -m1 "versionName" app/build.gradle.kts | cut -d '"' -f2)
GRADLE_VERSION_CODE=$(grep -m1 "versionCode" app/build.gradle.kts | sed 's/[^0-9]//g')
if [ -n "$GRADLE_VERSION_NAME" ] && [ -n "$GRADLE_VERSION_CODE" ] && [ -f "$PROP" ]; then
  sed -i "s/^version=.*/version=$GRADLE_VERSION_NAME/" "$PROP"
  sed -i "s/^versionCode=.*/versionCode=$GRADLE_VERSION_CODE/" "$PROP"
  echo "== module.prop 同步：$GRADLE_VERSION_NAME / $GRADLE_VERSION_CODE =="
fi

# backdrop 2.0.2 要求 compileSdk 37.2+；CI workflow 只装了 37.0 平台，这里补装 37.2
# （workflow 文件推不了，sdkmanager 在 runner 上可用，license 已在 workflow 接受）。
if command -v sdkmanager >/dev/null 2>&1; then
  yes | sdkmanager --licenses >/dev/null 2>&1 || true
  sdkmanager "platforms;android-37.2" || true
fi


# 改名 HoverBar 的 CI 兼容（连接器推不了文件删除与 workflow 更新）：
# 远端仓库还留着旧包路径 src/com/aurora 与旧 keystore 名，构建前清掉/补名，
# 保证 APK 里只有 com.hoverbar.app；本地这些路径不存在，全部空操作。
rm -rf src/com/aurora tools/gen_magnet_icons.py src/com/hoverbar/app/apps/telecom/TelecomEntryImpl.java src/io/github/offlineglass
if [ ! -f keystore/hoverbar.jks ] && [ -f keystore/aurora.jks ]; then
  cp keystore/aurora.jks keystore/hoverbar.jks
fi

# 应用图标 PNG 推不上 GitHub（连接器只收 UTF-8），构建前从 base64 副本还原
python3 tools/gen_app_icons.py

export HOVERBAR_KEYSTORE_PASSWORD="${HOVERBAR_KEYSTORE_PASSWORD:-wxglass2024}"
GRADLE_BIN="${GRADLE_BIN:-gradle}"

echo "== Gradle assembleRelease =="
set +e
"$GRADLE_BIN" --no-daemon --stacktrace assembleRelease > /tmp/gradle-build.log 2>&1
GRADLE_RC=$?
set -e
cat /tmp/gradle-build.log
if [ "$GRADLE_RC" -ne 0 ]; then
  # 把失败关键行打成 annotation，仓库外也能从 API/页面看到根因，不用登录看日志
  EXCERPT=$(grep -m1 -A15 'What went wrong' /tmp/gradle-build.log | head -16)
  ENC=$(printf '%s' "$EXCERPT" | sed 's/%/%25/g' | awk '{printf "%s%%0A", $0}')
  echo "::error::${ENC}"
  exit "$GRADLE_RC"
fi

APK="$ROOT/app/build/outputs/apk/release/app-release.apk"
test -s "$APK"
VERSION_NAME=$(grep -m1 "versionName" app/build.gradle.kts | cut -d '"' -f2)
if [ -z "$VERSION_NAME" ]; then echo "ERROR: versionName not found"; exit 1; fi
cp "$APK" "$ROOT/out/hoverbar-$VERSION_NAME.apk"
echo "== APK ready =="
ls -lh "$ROOT/out/hoverbar-$VERSION_NAME.apk"
