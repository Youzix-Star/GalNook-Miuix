把要内置的运行环境 APK 放在这个目录（assets/engines/），文件名随意，扩展名必须是 .apk。

App 的行为：
- 首次进本地模式时，如果这里放了 apk，弹窗会出现「安装内置运行环境（N）」按钮，点了会逐个拉起系统安装器；
- 装完自动探测包名写进 files/local_runtime/config.json，之后启动游戏直接用它；
- 这里没有 apk 时退回在线补丁（bd 目录里的 local-runtime.zip）。

注意：
- 只放你有权分发的开源引擎包（例如 ONScripter、Tyrano、Artemis、Kirikiroid2 的公开版本），商业游戏引擎不要打包进 APK；
- APK 体积上限 60 MB，放之前先看包大小；
- 这些文件会随 APK 发布，别把密钥、存档、游戏本体放进来。
