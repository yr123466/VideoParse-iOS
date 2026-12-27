# 第三方组件与变更

此目录不捆绑 Cobalt 代码或标识。构建脚本检出 [imputnet/cobalt 固定提交](https://github.com/imputnet/cobalt/tree/a636575b09de1fc55d9b8cd98cac88f5f2f16b42)。

- [Cobalt Web](https://github.com/imputnet/cobalt/blob/a636575b09de1fc55d9b8cd98cac88f5f2f16b42/web/README.md#license) 由 imput 与贡献者维护，采用 [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)。保留原界面、署名和社区实例标识，仅配置本机处理服务。仅限非商业部署，品牌另有使用条件。
- [Cobalt API](https://github.com/imputnet/cobalt/blob/a636575b09de1fc55d9b8cd98cac88f5f2f16b42/api/LICENSE) 采用 AGPL-3.0。2026-12-27 的 [prepare_cobalt.py](prepare_cobalt.py) 对 API 的内部流地址保留媒体扩展名、注册相同校验的本地路由、对 HLS 指定容器并避免重复预估长度、允许无音轨输入。该补丁按 AGPL-3.0 提供，不更改 Web。见 [完整上游源代码](https://github.com/imputnet/cobalt/archive/a636575b09de1fc55d9b8cd98cac88f5f2f16b42.tar.gz)、[构建脚本](build.sh) 和 [运行配置](run.sh)。如对外提供修改版服务，请显著提供实际运行版本的完整对应源码、修改记录、许可证和构建文件，保留原版权声明。不要上传密钥、运行目录或用户数据。
- 浏览器、FFmpeg 和 Python 依赖独立安装。未提供第三方媒体的再分发许可。
