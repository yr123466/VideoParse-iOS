# 快析 · 30 家网页解析服务接入评估

2026-12-27 ｜ iOS 26 快析 1.6.0 代码基线 ｜ 仅评估用户指定名单

## 决策

只把 **Cobalt 自托管版** 做成可选接入。它使用自有服务器上的原版网页，不调用 cobalt.tools 的公共处理实例。本轮实测的适用平台是 **Bluesky**。这是非商业自托管方案，软件许可不包含免费服务器、带宽或第三方媒体权利。名单内没有通过全部门槛的免费公共托管视频 API，亦没有新增经验证的抖音、小红书或快手备用线路。

自动化采用真实 Chromium 填表、点击网页按钮并读取本机处理实例的响应，校验文件后交给快析。公开网页允许手动下载，不代表网站授权第三方批量提交。需要人机验证、登录、付费或专门申请的服务未进行模拟提交。没有采集隐藏签名、Cookie、私有端点或代用户开通账号。

**范围与口径**：本次从同一环境对每个首页做一次常规 HTTPS GET，跟随公开跳转。26 个返回 200，3 个返回 403，1 个返回 530。200 仅指拿到页面，不能证明解析可用或可以自动化。403/530 也不代表全球不可用。平台列为官网示例，非逐平台实测。除 Cobalt 外未提交媒体。数字额度区分网页使用与程序调用。「未证实」表示公开页面及检索到的站方资料中未找到足够证据，不等于确实不存在。未披露速率一律不当作无限。每行域名链接到首页，右栏给出补充的一手资料。

## 逐站核对

| # | 网站和首页状态 | 平台示例 | 免费额度 | 开发者接口、授权及限流 | 决策和证据 |
|---|---|---|---|---|---|
| 01 | [snapany.com](https://snapany.com/) 200 | YouTube、Instagram、TikTok、X、B站 | 开发者新户 50 积分，非持续配额 | Bearer API，1,200 次/分钟/Key，超限 429。网页个人使用 | 排除积分制。[快速开始](https://platform.snapany.com/docs) · [限流](https://platform.snapany.com/zh/docs/authentication) · [条款](https://snapany.com/article/terms-of-service) |
| 02 | [dy.kukutool.com](https://dy.kukutool.com/) 200 | 小红书、快手、微博、B站、实况图 | 网页免费，未见数字 | 未证实开放 API，条款禁止批量或自动化，阈值未披露 | 排除模拟。[条款](https://dy.kukutool.com/en/terms) |
| 03 | [downswift.com](https://downswift.com/) 200 | TikTok、Instagram、X、抖音、小红书 | 网页称不限次 | 个人非商用，自动化需文档规定的密钥、遵守速率，未核实持续免费 Key 与阈值 | 缺少授权凭据，暂缓。[条款](https://downswift.com/legal/terms/) |
| 04 | [clickdown.net](https://clickdown.net/) 200 | 抖音、B站、小红书、TikTok | 网页免费，次数未证实 | 仅自有或授权公开内容，禁止批量滥用。未证实开放 API、应用嵌入权和速率 | 授权不足。[条款](https://clickdown.net/terms/) |
| 05 | [akvideo.cc](https://akvideo.cc/) 200 | 抖音、B站、快手、小红书、YouTube | 网页宣称免费，次数未证实 | 未证实第三方 API、自动化许可或数字限流 | 官网提供交互表单，缺接入依据 |
| 06 | [mytoolset.cc](https://mytoolset.cc/) 200 | 抖音、快手、微博、B站、小红书 | 网页称不限次 | 禁止嵌入其他产品、通用下载代理及脚本批量调用，存在频率和签名控制 | 明确排除。[使用规范](https://www.mytoolset.cc/terms) |
| 07 | [dyxhsdownloader.com](https://dyxhsdownloader.com/) 200 | 抖音、小红书、快手、微博、X、Reddit | 网页称不限次 | 没有核实到对外 API、自动化许可和程序限流 | 网站免费说明不构成调用授权 |
| 08 | [paste2vid.com](https://paste2vid.com/) 200 | 网页含视频号、抖音、TikTok 等，开发者套餐注明目前仅国内平台 | 网页免费，接口成功扣 1 点或消耗会员日额度 | X-API-Key，业务码 300 可表示鉴权、余额或限流，未证实固定免费速率 | 排除收费 API。[接口](https://api.paste2vid.com/docs) · [套餐](https://api.paste2vid.com/pricing) |
| 09 | [downvideo.app](https://downvideo.app/) 200 | YouTube、TikTok、Instagram、X | 网页免费，任务额度未确认 | 官方 MCP 和 Skill 需个人会话令牌与安全验证，受队列与用量限制 | 未获公用代理授权，不共享会话。[MCP](https://downvideo.app/mcp-guide) · [条款](https://downvideo.app/terms) |
| 10 | [clipsey.com](https://clipsey.com/) 200 | Twitch Clips | 称无每日上限 | 网页及浏览器扩展，未证实公共 API、嵌入权和速率 | 不复用网站对 Twitch 的内部调用。[条款](https://clipsey.com/tos) |
| 11 | [cobalt.tools](https://cobalt.tools/) 200 | 项目支持 Bluesky、B站、TikTok、Vimeo 等，本轮只开 Bluesky | 自托管免软件调用费，运行成本自理 | API 为 AGPL-3.0，Web 为 CC BY-NC-SA 4.0，有品牌要求。实测本机处理接口 20 次/60 秒。公用实例须另获许可 | **仅接自托管实例**。[文档](https://github.com/imputnet/cobalt/blob/main/docs/api.md) · [Web 许可](https://github.com/imputnet/cobalt/blob/main/web/README.md) · [部署说明](../gateway/NOTICE.md) |
| 12 | [9xbuddy.com](https://9xbuddy.com/) 200 | YouTube、Vimeo、小红书、B站、X | 网页免费，广告支持 | 未证实网站对第三方开放 API、网页模拟或速率 | 客户端和支持列表不代表 API 授权。[平台目录](https://9xbuddy.com/sites) |
| 13 | [saveio.app](https://saveio.app/) 200 | TikTok、Instagram、YouTube、X、Reddit | 网页免费，无明确程序额度 | 个人使用，未核实第三方授权接口与速率 | 不嵌入。[条款](https://www.saveio.app/en/terms) |
| 14 | [postdown.app](https://postdown.app/) 200 | Instagram、Threads、Facebook、X、TikTok | 有每日限制，具体数值未披露 | 禁止自动或批量运行，禁止在站外使用其 API；有安全验证 | 明确排除。[条款](https://postdown.app/terms) · [隐私](https://postdown.app/privacy) |
| 15 | [vidsip.com](https://vidsip.com/) 200 | TikTok、Instagram、Facebook、X、Pinterest | 网页称不限次 | 条款页使用 Vidro 名称，说明个人非商用，禁止脚本批量下载，无已核实开放 API 或速率 | 权属与授权均需确认。[条款](https://vidsip.com/terms) |
| 16 | [socialvids.net](https://socialvids.net/) 200 | TikTok、Instagram、Pinterest、X、Facebook、Reddit | 网页称不限次 | 博客提到快捷指令接口，条款限个人使用。未证实可为第三方 App 提供服务、可用 Key 或速率 | 不据博客推定授权。[条款](https://www.socialvids.net/terms) · [博客](https://www.socialvids.net/blog/download-tiktok-without-watermark-iphone) |
| 17 | [anysaver.app](https://anysaver.app/) 200 | Instagram、TikTok、Facebook、X、Threads | 首页称无每日限制 | 仅个人离线使用，条款要求不要用脚本、机器人或批量请求；未核实开放 API | 排除模拟。[条款](https://anysaver.app/terms) |
| 18 | [dotplays.com](https://dotplays.com/) 200 | 当前主页为浏览器游戏、游戏素材 | 未确认视频解析服务 | 未核实解析 API；公平使用条款禁止自动化与批量使用，可限流或封禁 | 业务不符。[条款](https://dotplays.com/terms) |
| 19 | [saverly.net](https://saverly.net/) 530 | 无法核实 | 未知 | 本次返回错误 1033，API、条款、限流均未知 | 服务不可验证，排除 |
| 20 | [socialsaver.net](https://socialsaver.net/) 200 | Instagram、TikTok、X、Facebook | 网页称无日限 | 未核实开放 API、自动化许可与程序速率 | 只有网页使用说明。[说明](https://socialsaver.net/download-social-media-videos) |
| 21 | [ssstik.io](https://ssstik.io/) 200 | TikTok 视频、音频 | 网页称不限次 | 未核实正式免费 API、第三方授权或程序限流 | 排除未授权自动提交 |
| 22 | [snaptik.app](https://snaptik.app/) 200 | TikTok | 网页免费、广告支持 | 限个人非商用，未核实第三方调用许可、程序额度或速率 | 排除。[条款](https://snaptik.app/landing/terms-of-service) |
| 23 | [snapinsta.to](https://snapinsta.to/) 403 | Instagram 视频、Reels、图片 | 站方页面描述免费，额度未证实 | 本次遇到浏览器验证，未证实开放 API、调用许可、速率 | 不绕过验证。[产品说明](https://snapinsta.to/en46) |
| 24 | [fastdl.app](https://fastdl.app/) 403 | Instagram 资料、视频、图片、Stories | API 价格、免费额度及频率未公开确认 | 有官方 API 介绍，需联系申请。首页与 MCP 页面在本环境不可用 | 未获接入资格。[API 介绍](https://fastdl.app/api) |
| 25 | [fdown.net](https://fdown.net/) 403 | Facebook | 开放接口额度未知 | 条款限制个人使用并禁止自动下载，本次出现验证页 | 排除。[条款](https://www.fdown.net/terms.php) |
| 26 | [twitsave.com](https://twitsave.com/) 200 | X / Twitter 视频 | 网页工具，程序免费额度未知 | 个人使用，禁止自动下载，未证实许可 API 或速率 | 排除。[条款](https://twitsave.com/terms) |
| 27 | [twdown.to](https://twdown.to/) 200 | X 视频、GIF、图片 | 网页免费，次数未知 | 疑似自动化或滥用流量可被限速或拒绝，未核实第三方免费 API | 排除。[条款](https://twdown.to/en/terms-of-service/) |
| 28 | [twitdown.org](https://twitdown.org/) 200 | X / Twitter | 网页称无日限 | 个人非商用，未确认面向应用的接口、许可或速率 | 排除。[条款](https://twitdown.org/terms) |
| 29 | [rapidsave.com](https://rapidsave.com/) 200 | Reddit 及部分外链视频 | 网页免费，接口额度未知 | 限个人用途，禁止机器人等自动下载，未核实另有开放 API | 排除。[条款](https://rapidsave.com/terms) |
| 30 | [expertsphp.com](https://expertsphp.com/) 200 | Pinterest 等，主页现为综合开发工具 | 站方工具可免费使用 | 条款允许合法的个人和商业工具使用，未证实允许自动代理、公开解析 API 或限流数值 | 未将第三方 API 介绍文章视为本站接口。[工具](https://www.expertsphp.com/pinterest-downloader/) · [条款](https://www.expertsphp.com/terms-and-condition/) |

## 实际接入与限制

仓库中的新通道是自托管 Cobalt Web + API 11.7.1，使用[固定源码](https://github.com/imputnet/cobalt/tree/a636575b09de1fc55d9b8cd98cac88f5f2f16b42)。Playwright 操作本机原版 Web 的输入框与下载按钮，读取自有实例的返回并校验媒体。没有调用官方公用实例。图片与图集受 ENABLE_COBALT 控制。视频还需 ENABLE_COBALT_VIDEO，默认关闭。开启后也只允许已测试的 Bluesky 链接。新渠道只返回实际读出的媒体、图集首图封面、帖子 URL 中的账号标识以及可测量的视频尺寸、时长与字节数。账号标识不等同于显示昵称。未伪造作者头像、点赞、清晰度选项或视频封面。

原综合、原画接口的结构与字段透传到旧模型，包括作者、封面、实况配对与多清晰度。原独立抖音专线与作者页未换服务。运行时优先匹配平台，具备原网关凭据时可对可恢复故障执行回退。当前未提供部署环境或新服务端凭据，未进行线上切流。配置、限额、时限及熔断策略见[运行手册](../gateway/README.md)。

## 验证记录

仅采用 Kenney 在公开帖子中声明为 CC0 的素材。所有链接都指向原发布页。样本复用不增加独立样本数量。

| 公开样本 | 真实网页操作和媒体检查 |
|---|---|
| [光照遮罩](https://bsky.app/profile/kenney.nl/post/3miy76ersoc25) | WebP 单图，46,004 字节，完整解码 |
| [Mini Dungeon](https://bsky.app/profile/kenney.nl/post/3mrrjlvasoc2x) | 双图，27,472 和 30,634 字节，逐张解码 |
| [圣诞帽](https://bsky.app/profile/kenney.nl/post/3n4pxpc54fc2w) | WebP 单图，15,380 字节，完整解码 |
| [输入图标演示](https://bsky.app/profile/kenney.nl/post/3lrfkfnywrc24) | 无声 H.264 MP4，1,294,024 字节，1286 × 720，14 秒、420 帧，指定区间返回 206 且字节正确 |

- 原始自托管版一度只有视频隧道地址，实际读取出现 500 或零字节。修正本地 HLS 分段扩展名、输入格式、长度预估和无音轨兼容后，短超时配置另出现一次 504。未把这些诊断阶段的失败计为成功。
- 在调整超时后的三轮网关回归中，4 个帖子每轮各执行一次，12/12 通过。视频请求分别约 17.4、25.1 和 22.1 秒。第三轮在独立视频开关加入后执行，测试进程显式开启视频。另通过真实启动脚本和本机 HTTP 端口独立请求同一视频两次，首次 502，第二次完整解码 420 帧。样本少、耗时波动大，视频尚不能列为稳定线路。
- 14 项自动化测试通过。单元测试使用合成数据验证选路、故障回退、超时、熔断和恢复、拒绝权限失败、429、配额、媒体过期、范围读取、原渠道字段、空媒体和默认关闭视频。测试不包含在网关没有密钥的情况下调用旧收费或受限接口。
- 旧网关的公开状态页返回 200，未用旧 IPA 中的 Key 进行业务测试。iOS 主程序和扩展完成[云端编译与归档校验](https://github.com/yr123466/VideoParse-iOS/actions/runs/52089680901)，未做真实 iPhone 签名安装或公网端到端验证。分支构建未发布 Release。
- 旧版曾在两个 Info.plist 中写入原密钥。新分支移除注入、清理旧本地配置、校验成包。历史分发包仍可能被读取，应先轮换密钥，再只向服务端注入新值。没有删除历史版本或撤销原凭据。

一次首页检查不代表持续在线，短期回归不能推导长期成功率。上线前要用部署地网络复验并观察分渠道统计，出现验证码、权限变化、收费变化或不稳定时关闭对应能力。
