# Package layout

内部 Java namespace 与 `applicationId` 已统一为 `com.yuan.musicbox`。

```text
com.yuan.musicbox
├── ui/                 Activity 与列表适配器
│   └── view/           自定义 View、渲染器、粒子、频谱刻度
├── playback/           PlaybackViewModel（UI 与播放器的边界）
├── audio/              Player / MidiPlayer / MusicBoxEngine / MIDI 工具
├── model/              NoteEvent / GridLine / VuLevel / FileItem
├── skin/               皮肤主题、色板、粒子配置
└── preferences/        SpectrumPreferences / SpritePreferences
```

规则：

- Activity 不要直接持有 `MidiPlayer`，播放状态统一走 `playback`。
- 自定义 View 不读取偏好或主题属性；由 Activity 注入 `SkinPalette` / 配置。
- `audio` 不依赖 `ui`。
- `model` 只放跨层数据，不放业务逻辑。
- JNI 类路径与 native 符号使用 `com.yuan.musicbox.audio.MusicBoxEngine` 和
  `com.yuan.musicbox.model.VuLevel`；修改包名时同步更新 `native-lib.cpp`。
- `MidiDroid` 已从 submodule vendor 为仓库内源码，保证 clone 后可直接构建；
  `oboe` 仍保留官方 submodule。
- `maestro/smoke.yaml`、`tools/playback-smoke.sh` 中的 app id 均为
  `com.yuan.musicbox`。
