# ByThen

ByThen 是这款安卓待办应用的暂定项目名。应用内名称暂不变。支持普通待办、带权重的分阶段待办、截止时间、提醒和桌面小组件。数据保存在设备上。

当前源码对应 0.4.16 交互预览版。要生成同一应用 ID 的预览包，使用 `build-preview.sh`，并设置 `BUILD_TOOLS`（Android Build Tools 35.0.1）、`ANDROID_JAR`（API 35）和 `ECJ_JAR`（Eclipse Java compiler 3.39.0）。建议使用 JDK 17。覆盖安装旧预览版需要使用既有签名，通过 `PREVIEW_KEYSTORE` 指定；仓库不包含签名文件。

后续测试 APK 放在 GitHub Releases，不提交到源码分支。

## 应用内检查更新

在首页左滑打开更新面板，右滑打开主题切换。仓库地址显示在「更新设置」中。App 匿名读取 ByThen 的公开 Releases，不需要登录或令牌。升级后会移除 App 内旧版保存的令牌。

自动检查默认关闭，只在回到前台时按需检查（每天最多一次），不在后台下载或安装。发布时使用 `v0.4.16` 这类三段式标签，并附上签名一致的 APK；草稿和无 APK 的条目不参与比较。下载与安装仍由浏览器及 Android 系统完成。

## App 与小组件的配色

主题色只维护在 `app/src/main/assets/index.html` 的共享色板里。Android 构建用 Python 3.9+ 从色板生成资源；小组件读取 App 中保存的主题，不独立保存或回写。
