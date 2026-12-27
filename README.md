# 快析 · Android

基于 VideoParseUnified 的 Android 版本。最低 Android 7.0，应用 ID 为 com.videoparse.yr。

手机使用单栏，宽度达到 760 dp 后输入与预览并排显示。支持素材库、批量下载、作者主页和三种本地解析模式。仅在获得作品与第三方服务授权后使用备用解析。解析会把作品链接发送给第三方，遇到验证时停止。

使用 JDK 21、Android SDK 36.1、Gradle Wrapper 构建。运行 `./gradlew :app:testDebugUnitTest :app:assembleRelease`。GitHub 构建不包含共享凭据或签名。个人构建可在未跟踪的 local.properties 设置 BUGPK_API_KEY。安装前使用自己的证书签名，升级安装需要保持证书一致。
