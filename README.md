# 推箱子 · Sokoban

一个精致的 Android 推箱子游戏：**155 个经典 Microban 关卡**，纯 Java + 自定义 `Canvas` 绘制，无第三方运行时依赖，完全离线，APK 约 260 KB。

| 游戏 | 选关 | 过关 |
| --- | --- | --- |
| ![home](docs/home.png) | ![levels](docs/levels.png) | ![win](docs/win.png) |

## 功能

- 155 个 Microban 关卡（David W. Skinner），难度渐进
- 三种操作方式：屏幕方向键、棋盘滑动、实体键盘（方向键 / WASD）
- 撤销（Z）、重开（R）、选关（L）；全部 155 关可自由选择
- 平滑移动动画、木箱 / 目标点 / 角色手绘风渲染、过关彩带、触感反馈
- 自动保存当前关卡、通关记录与每关最佳步数
- 深色主题、自适应 launcher 图标，适配小屏、全面屏、平板
- 无广告、无内购、无联网权限

## 构建

要求：JDK 17+、Android SDK（platform 34 + build-tools 34），或任意较新的 platform/build-tools。

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
./build.sh
# 输出 build/sokoban.apk
```

脚本依次执行：`aapt2 compile/link` → `javac` → `d8` → `zipalign` → `apksigner`，不依赖 Gradle/AGP。

## 项目结构

```
AndroidManifest.xml        应用清单（minSdk 24 / targetSdk 34）
src/com/qoder/sokoban/
  MainActivity.java        沉浸式入口，返回键处理
  GameView.java            全部 UI 与交互：棋盘、控件、弹窗、动画、彩带
  Game.java                纯逻辑：移动、推箱、撤销、重置、胜利判定
  Levels.java              155 个 Microban 关卡数据
res/                       主题、应用名、自适应图标
docs/                      README 截图
build.sh                   可复现构建脚本
```

渲染全部由代码完成：墙壁、地板、目标点、木箱、角色、按钮、图标均为 `Canvas` 绘制，无位图素材（仅 launcher 图标）。

## 玩法

把所有木箱推到金色目标点即过关。箱子只能推、不能拉；推到墙角等位置可能形成死局，可用「撤销」或「重开」。

## 关卡版权

关卡数据来自 **David W. Skinner** 的 *Microban* 关卡集（可自由分发）。代码未附带开源许可证文件；如需再分发代码请先与仓库所有者确认。

## 说明

仓库不包含构建产物与签名文件（见 `.gitignore`）。
