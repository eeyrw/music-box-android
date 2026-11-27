#!/usr/bin/env bash
# 最快的播放状态回归：不点 UI，直接用 debug intent 驱动。
# 需要先安装 debug APK，并且设备只连接一台（或设置 ANDROID_SERIAL）。
set -euo pipefail

PKG="com.yuan.musicbox"
ACTIVITY="$PKG/.ui.MainActivity"
ASSET="${1:-midi-sample/154.mid}"
ADB="${ADB:-adb}"

$ADB shell am force-stop "$PKG"
sleep 1
$ADB shell am start -n "$ACTIVITY" --es debugAsset "$ASSET"
sleep 2
$ADB shell am start --activity-single-top -n "$ACTIVITY" --es debugAction pause
sleep 1
$ADB shell am start --activity-single-top -n "$ACTIVITY" --es debugAction play
sleep 1
$ADB shell am start --activity-single-top -n "$ACTIVITY" --es debugAction stop
sleep 1
$ADB shell am start --activity-single-top -n "$ACTIVITY" --es debugSpectrumMode fft
sleep 1
$ADB shell am start --activity-single-top -n "$ACTIVITY" --es debugSpectrumMode filterbank

echo "OK: asset=$ASSET"
