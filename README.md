# 快析 · Android

基于 VideoParseUnified 的 Android 版本。最低 Android 7.0，应用 ID 为 com.videoparse.yr。

小红书与 X 使用综合接口优先，遇到超时、错误或空媒体时切换到对应的公开接口。备用请求不携带个人密钥，限流时暂停。小红书多段实况按图片序号切换，X 视频按码率排序。

手机使用单栏，宽度达到 760 dp 后输入与预览并排显示。支持素材库、批量下载、作者主页和三种本地解析模式。仅在获得作品与第三方服务授权后使用备用解析。解析会把作品链接发送给第三方，遇到验证时停止。

使用 JDK 21、Android SDK 36.1、Gradle Wrapper 构建。运行 `./gradlew :app:testDebugUnitTest :app:assembleRelease`。GitHub 构建不包含共享凭据或签名。个人构建可在未跟踪的 local.properties 设置 BUGPK_API_KEY。安装前使用自己的证书签名，升级安装需要保持证书一致。
