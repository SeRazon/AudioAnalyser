# AudioAnalyser

桌面端 **音频频谱与时间轴打点编辑器（Audio Spectrum & Timeline Marker Editor）**，基于 Java 21+、非模块化 JavaFX + AtlantaFX (`PrimerDark`) 与 Java Sound API 构建。

## 核心特性

- **音频解码与高精度主时钟**：通过 `javax.sound.sampled` + `mp3spi` / `jlayer` 解码 WAV 与 MP3，统一转换为 16-bit Signed PCM 内存数组；播放时钟严格基于 `SourceDataLine.getMicrosecondPosition()` + Seek 偏移量，由 JavaFX `AnimationTimer` 每帧同步。
- **实时 FFT 频谱**：手写 2048 点 Cooley-Tukey FFT，内置 Hann 窗、40 Hz–20 kHz 对数频率分桶（60 频段）与峰值重力缓降动画。
- **可视化策略切换**：基于策略模式支持 `平滑柱状`、`对称镜像`、`平滑曲线` 三种实时频谱渲染风格。
- **时间轴与打点工作流**：
  - 滚轮以鼠标为中心缩放时间轴，`Shift + 拖拽` 或中键拖拽平移视口，`全览` 一键重置缩放。
  - 支持设置 BPM 与开启节拍网格吸附（导入音频时自动识别 BPM 与节拍起点，亦可点击 `测速` 重新分析；拖拽标记时按住 `Alt` 可临时忽略吸附）。
  - 命令模式实现打点增删、移动与重命名，支持 `Ctrl+Z` / `Ctrl+Y`（或 `Ctrl+Shift+Z`）撤销/重做。
  - 支持 **一键自动打点**（按 BPM 节拍、按小节、按音频重音峰值）及 **一键自动打点并导出**（`.json` / `.lrc`），同样支持单步 `Ctrl+Z` 撤销。
  - 支持导出结构化 `.json` 与标准 `.lrc` 时间戳文件。

## 快捷键

| 快捷键 / 操作 | 功能 |
|---|---|
| `Space` | 播放 / 暂停 |
| `M` | 在当前播放游标处添加标记点 |
| 点击标记轨 / `Ctrl + 点击`波形 | 在点击位置添加标记点 |
| 拖拽标记点 | 移动标记点（支持 BPM 吸附） |
| 双击标记点 / `F2` | 内联重命名标记点 |
| `Delete` / `Backspace` / 右键标记 | 删除选中标记点 |
| `Ctrl+Z` / `Ctrl+Y` | 撤销 / 重做 |
| `Left` / `Right` (`Shift`) | 游标步进 ±1s（±0.1s） |
| 鼠标滚轮 | 缩放时间轴 |

## 构建与运行

### 环境要求
- JDK 21+（包含 `jpackage`）
- Maven 3.9+

### 运行测试与开发启动

```bash
mvn test
mvn javafx:run
```

### Windows 一键绿色打包（免安装、无需目标机安装 Java）

```powershell
.\package-windows.ps1
```

或双击 `package-windows.bat`。脚本将自动执行 `mvn clean package` 并调用 `jpackage --type app-image` 在 `dist\AudioAnalyser\` 生成包含独立精简 JRE 与 `AudioAnalyser.exe` 的绿色运行目录（不依赖 WiX）。
