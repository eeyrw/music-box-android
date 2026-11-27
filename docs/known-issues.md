# Known issues / follow-ups

记录当前审计中发现、但暂未处理的问题。按风险排序，修复时请连同对应模块一起回归。

## 高优先级

- **Oboe 流重启在音频回调线程执行**
  `app/src/main/cpp/MusicBoxEngine.cpp` 的 `restart()` 由 `DefaultAudioStreamCallback` 的
  `onErrorAfterClose` 直接调用，会在实时音频线程里 `start()`（创建/替换流、
  分配 shared_ptr）并启动/join visual 线程，同时与 `pause()`、析构竞态。
  建议：转到专用线程执行，增加 `shuttingDown` 原子标志，并在析构时 join 该线程。

- **MidiProcessor 的 reset/start 缺少 generation 保护**
  `MidiDroid/.../MidiProcessor.java` 的 `reset()` 仍只 `join(1000)`；超时后旧 process
  线程可能继续写入 `mTicksElapsed/mMsElapsed`，并在退出时调用 `onStop`，污染下一次播放。
  建议：`mGeneration` + 中断/等待；旧线程检测 generation 变化后自行退出，只有确认
  join 完成后才重置状态/重建事件队列。

- **PlaybackViewModel.onCleared 在主线程拆除引擎**
  `PlaybackViewModel.onCleared()` 同步执行 `player.releaseResource()`，其中包含
  Player/Processor 的 1s join 和 native 流关闭；慢设备上可能卡主线程。
  建议：将拆除放到后台线程，并先 `mainHandler.removeCallbacksAndMessages(null)`。

- **playMidiFile 与 releaseResource 的窄竞态**
  解析线程可能已通过 `released` 检查，却在主线程 release 之后才设置新的
  `mProcessor` / 触发 listener。虽然最后会检查 `released` 并清理，但仍有窗口。
  建议：统一锁或把 cancel token 贯穿解析过程。

## 中优先级

- **PianoRoll 双时钟**
  `setPlaybackTime()` 以绝对时间重设 `lastFrameNanos`，Choreographer 循环又按墙钟推进；
  note-on 间隔较长时会出现自由运行后回拉。建议播放中只由引擎时间驱动，
  Choreographer 仅负责重绘/插值。

- **PinnedSnapshot 只支持单消费者**
  当前只有一个 visual Timer 读取，若未来增加读取方，`pinned` 需要改成计数器
  （fetch_add/fetch_sub），否则两个消费者会互相解除 pin。

- **reset 帧与采样帧发布顺序**
  `resetSynthesizer()`/`setSpectrumMode()` 会发布静音帧，理论上可能覆盖随后写入的新帧。
  建议在 publish 顺序上明确 reset 只作为下一次 block 之前的占位，或跳过 reset 发布。

- **note sprite bitmap 生命周期**
  `PianoRollView.setNoteSprites()` 每次重建会重新 decode 最多 6 张 160px ARGB；当前只在
  下一次 setNoteSprites 回收，Activity detach 时没有主动释放。建议在
  `onDetachedFromWindow()` 回收，或在 ViewModel/资源层缓存。

- **startInternalTimer 复用 TimerTask**
  当前依赖 `stopInternalTimer()` 同时置空 Timer 和 Task 才不会重复 schedule。
  建议每次 start 新建 Timer/TimerTask，避免未来路径抛出 `IllegalStateException`。

## 低优先级

- `Player` 在构造函数中启动 worker，`this` 提前逃逸；目前字段有 null 检查，建议改为
  显式 `start()` 在子类构造末尾调用。
- `BaseActivity.skinRecreatePending` 没有显式清理；若 `recreate()` 被系统合并/丢弃，
  旧实例可能一直走 early-return。已在 onResume 加 `isFinishing/isChangingConfigurations`
  防护，仍可再加一个状态复位。
- 进程死亡后曲目从 0 开始恢复（不保留播放位置/移调）；这是移除 seek hack 后的已知取舍。
- debug 构建的 debug intent 入口依赖 `android:exported="true"`，仅用于本地测试；
  不要在可分发构建中开放。
- 未实际运行 Maestro：`maestro/smoke.yaml` 只是流程样例，`tools/playback-smoke.sh`
  已验证 debug intent 路径。

## 已修复（避免重复审计）

- 录屏 onPause→onResume（无 onStop）导致 visual `attached` 丢失、View 卡最后一帧。
- 皮肤重建导致播放从头开始（ViewModel 保留 + debug extras 只消费一次）。
- debug intent 在皮肤/配置重建时重放。
- 重复 MainActivity（`singleTask`）。
- MidiProcessor 监听器表 HashMap → ConcurrentHashMap/CopyOnWriteArrayList。
- native visualCalc start/stop join 死锁（mutex）。
- 频谱 filterbank 单帧暴冲：Q 上限、3 帧中值、9dB/帧斜率、非有限值归静音。
- QR/URI 来源的 SavedStateHandle 恢复 + `ACTION_OPEN_DOCUMENT` 持久 URI 权限。
