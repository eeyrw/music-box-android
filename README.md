# Music Box

Android MIDI 播放器 / 可视化玩具：WaveTable 合成器、钢琴卷帘、频谱/波形/VU 表、
可切换皮肤、提示性 sprite 音符与环境粒子，以及二维码/本地 MIDI 导入。

## 环境

- Android Studio JBR：`/usr/local/android-studio/jbr`
- minSdk 24 / targetSdk 33
- 内部 namespace 与 applicationId：`com.yuan.musicbox`

```bash
JAVA_HOME=/usr/local/android-studio/jbr ./gradlew :app:assembleDebug
JAVA_HOME=/usr/local/android-studio/jbr ./gradlew :app:assembleRelease
```

## 结构

```text
com.yuan.musicbox
├── ui/                 Activity、Adapter
│   └── view/           自定义 View、渲染器、粒子、频谱刻度
├── playback/           PlaybackViewModel（UI/播放器边界）
├── audio/              Player / MidiPlayer / MusicBoxEngine / MIDI 工具
├── model/              NoteEvent / GridLine / VuLevel / FileItem
├── skin/               主题、色板、皮肤与粒子配置
└── preferences/        频谱/精灵偏好
```

详细约束见 [docs/package-layout.md](docs/package-layout.md)。

## 文档

- [包结构与命名](docs/package-layout.md)
- [Release 构建与签名](docs/release.md)
- [已知问题与后续项](docs/known-issues.md)

## 语言

默认中文；`app/src/main/res/values-en` 提供英文资源。系统语言为 English 时，
主界面、设置页、皮肤名、错误提示和无障碍描述会自动切换为英文。

## 调试入口

debug 包支持直接通过 intent 播放/暂停/停止，不需要点 UI：

```bash
adb shell am start -n com.yuan.musicbox/.ui.MainActivity \
  --es debugAsset midi-sample/twinkle.mid
adb shell am start --activity-single-top \
  -n com.yuan.musicbox/.ui.MainActivity --es debugAction pause
```

也可以运行 [tools/playback-smoke.sh](tools/playback-smoke.sh)，或使用
[maestro/smoke.yaml](maestro/smoke.yaml)；换曲回归用
[maestro/switch-tracks.yaml](maestro/switch-tracks.yaml)：

```bash
maestro --device emulator-5554 test maestro/switch-tracks.yaml
```

## 签名

本地 `release.keystore` / `keystore.properties` 不入库，详见
[docs/release.md](docs/release.md)。
