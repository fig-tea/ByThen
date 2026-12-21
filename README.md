# ByThen

ByThen 是这款安卓待办应用的暂定项目名。应用内名称暂不变。支持普通待办、带权重的分阶段待办、截止时间、提醒和桌面小组件。数据保存在设备上。

当前源码对应 0.4.13 交互预览版。要生成同一应用 ID 的预览包，使用 `build-preview.sh`，并设置 `BUILD_TOOLS`（Android Build Tools 35.0.1）、`ANDROID_JAR`（API 35）和 `ECJ_JAR`（Eclipse Java compiler 3.39.0）。建议使用 JDK 17。覆盖安装旧预览版需要使用既有签名，通过 `PREVIEW_KEYSTORE` 指定；仓库不包含签名文件。

后续测试 APK 放在 GitHub Releases，不提交到源码分支。
