import SwiftUI
import UIKit

struct ParseView: View {
    @State private var showLocal = false

    @EnvironmentObject private var store: AppStore

    private var isLoading: Bool {
        if case .loading = store.parseState { return true }
        return false
    }

    var body: some View {
        GeometryReader { space in
            if space.size.width >= 760 && !typeSize.isAccessibilitySize {
                HStack(alignment: .top, spacing: 22) {
                    ScrollView(showsIndicators: false) {
                        VStack(spacing: 18) {
                            controls
                            if !store.history.isEmpty { recentSection }
                        }.padding(.vertical, 16).padding(.horizontal, 4)
                    }
                    .frame(width: min(450, max(338, space.size.width * 0.39)))
                    ScrollView {
                        VStack(spacing: 16) {
                            if case .idle = store.parseState {
                                if store.history.isEmpty {
                                    ContentUnavailableView("作品预览", systemImage: "rectangle.on.rectangle.angled",
                                        description: Text("解析后可在这里预览视频和图集、切换清晰度或保存到相册。"))
                                        .frame(minHeight: max(260, space.size.height * 0.68))
                                } else {
                                    Text("最近作品").font(.headline).frame(maxWidth: .infinity, alignment: .leading)
                                    ForEach(store.history.prefix(8)) { item in RecentRow(item: item) }
                                }
                            } else { resultSection }
                        }.padding(.vertical, 16).padding(.horizontal, 4)
                    }
                }.padding(.horizontal, 20).frame(maxWidth: 1380).frame(maxWidth: .infinity)
            } else {
                ScrollView(showsIndicators: false) {
                    VStack(spacing: 13) {
                        controls
                        resultSection
                        if !store.history.isEmpty { recentSection }
                    }.padding(.horizontal, 15).padding(.top, 13).padding(.bottom, 24)
                        .frame(maxWidth: 680).frame(maxWidth: .infinity)
                }
            }
        }
        .sheet(isPresented: $showLocal) { LocalPanel() }
        .toolbar {
            Button("本地解析", systemImage: "square.stack.3d.up") { showLocal = true }.disabled(isLoading)
            NavigationLink { FavoriteAuthors() } label: { Label("收藏作者", systemImage: "person.2") }
            NavigationLink { PlatformsView().navigationTitle("支持平台") } label: { Label("平台", systemImage: "safari") }
        }
        .background {
            if case .success(let response) = store.parseState { CoverGlow(link: response.data?.cover ?? "") }
        }
        .scrollDismissesKeyboard(.interactively)
    }

    @Environment(\.dynamicTypeSize) private var typeSize
    private var controls: some View {
        VStack(spacing: 13) {
            if store.clipboardHint {
                clipboardBanner
            }
            if case .idle = store.parseState {
                VStack(spacing: 8) {
                    Image(systemName: "play.square.stack.fill").font(.system(size: 46)).foregroundStyle(.teal.gradient)
                    Text("你好，今天想收藏什么？").font(.title3.bold())
                }.padding(.vertical, 18)
            }
            TextField("粘贴分享文案或链接", text: $store.inputText, axis: .vertical)
                .lineLimit(3...7)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .padding(20)
                .glassEffect(.regular, in: .rect(cornerRadius: 26))
            EngineBar()
            if OpenMedia.route(AppStore.extractURL(store.inputText)) != nil {
                Text("综合解析失败后，作品链接将交给第三方备用接口。")
                    .font(.footnote).foregroundStyle(.secondary)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            GlassEffectContainer {
                HStack {
                    Button("粘贴", systemImage: "doc.on.clipboard") { store.pasteFromClipboard(auto: true) }
                    if !store.inputText.isEmpty {
                        Button("清空", systemImage: "xmark") { store.clearInput() }.labelStyle(.iconOnly)
                    }
                    Spacer()
                    Button("开始解析", systemImage: "arrow.right") {
                        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
                        store.parse()
                    }
                    .buttonStyle(.glassProminent)
                    .disabled(isLoading || store.inputText.isEmpty)
                }.buttonStyle(.glass).controlSize(.large)
            }
        }
    }

    // MARK: 剪贴板提示

    private var clipboardBanner: some View {
        HStack(spacing: 10) {
            Image(systemName: "doc.on.clipboard.fill")
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(Theme.primary)

            VStack(alignment: .leading, spacing: 1) {
                Text("检测到剪贴板中可能有视频链接")
                    .font(.system(size: 11.5, weight: .semibold))
                    .foregroundColor(Theme.textPrimary)
                Text("点击右侧按钮粘贴并解析")
                    .font(.system(size: 10))
                    .foregroundColor(Theme.textSecondary)
                    .lineLimit(1)
            }

            Spacer(minLength: 0)

            Button {
                store.applyClipboardSuggestion()
            } label: {
                Text("一键解析")
            }
            .buttonStyle(SoftButtonStyle(tint: Theme.primary, filled: true))

            Button {
                store.dismissClipboardSuggestion()
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(Theme.textTertiary)
                    .padding(5)
            }
            .buttonStyle(PlainButtonStyle())
        }
        .padding(11)
        .background(Theme.primary.opacity(0.07))
        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 13, style: .continuous)
                .stroke(Theme.primary.opacity(0.20), lineWidth: 1)
        )
    }

    // MARK: 顶部横幅

    @ViewBuilder
    private var resultSection: some View {
        switch store.parseState {
        case .idle:
            EmptyView()
        case .loading:
            loadingCard
        case .failure(let message):
            failureCard(message)
        case .success(let response):
            if let data = response.data {
                ResultCard(response: response, data: data)
            } else {
                failureCard("接口未返回有效数据")
            }
        }
    }

    private var loadingCard: some View {
        CardBox(padding: 24) {
            VStack(spacing: 12) {
                ProgressView()
                    .scaleEffect(1.1)
                    .tint(Theme.primary)
                Text("正在请求无水印高清源…")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(Theme.textPrimary)
                Text("连接云端解析节点中，通常 3-10 秒完成")
                    .font(.system(size: 11))
                    .foregroundColor(Theme.textSecondary)
            }
            .frame(maxWidth: .infinity)
        }
    }

    private func failureCard(_ message: String) -> some View {
        CardBox(padding: 18) {
            VStack(spacing: 10) {
                HStack(spacing: 8) {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .foregroundColor(Theme.coral)
                    Text("解析未能完成")
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundColor(Theme.textPrimary)
                    Spacer(minLength: 0)
                }
                Text(message)
                    .font(.system(size: 11.5))
                    .foregroundColor(Theme.textSecondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)

                HStack {
                    Button {
                        store.retry()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "arrow.clockwise").font(.system(size: 9, weight: .bold))
                            Text("重试解析").font(.system(size: 11.5))
                        }
                    }
                    .buttonStyle(SoftButtonStyle(tint: Theme.primary, filled: true))
                    Spacer()
                }
            }
        }
    }

    // MARK: 最近记录

    private var recentSection: some View {
        VStack(spacing: 9) {
            HStack(spacing: 7) {
                Image(systemName: "clock.arrow.circlepath")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(Theme.textSecondary)
                Text("解析记录")
                    .font(.system(size: 13.5, weight: .bold))
                    .foregroundColor(Theme.textPrimary)
                Text("\(store.history.count)")
                    .font(.system(size: 9.5, weight: .bold))
                    .foregroundColor(Theme.primary)
                    .padding(.horizontal, 6)
                    .padding(.vertical, 2)
                    .background(Theme.primary.opacity(0.12))
                    .clipShape(Capsule())
                Spacer()
                Button {
                    store.selectedTab = 1
                } label: {
                    HStack(spacing: 3) {
                        Text("进入素材库").font(.system(size: 10.5, weight: .semibold))
                        Image(systemName: "chevron.right").font(.system(size: 8, weight: .bold))
                    }
                    .foregroundColor(Theme.primary)
                }
                .buttonStyle(PlainButtonStyle())
            }

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 12) {
                    ForEach(Array(store.history.prefix(10))) { item in
                        Button { store.loadHistoryItem(item) } label: {
                            VStack(alignment: .leading) {
                                RemoteImage(url: item.coverUrl).frame(width: 136, height: 106).clipShape(.rect(cornerRadius: 18))
                                Text(item.displayTitle).font(.subheadline.bold()).lineLimit(1)
                                Text(item.displayAuthor).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                            }.frame(width: 136, alignment: .leading)
                        }.buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(.top, 4)
    }

}

// MARK: - 解析结果卡片

struct ResultCard: View {
    @State private var editLive = false

    @EnvironmentObject private var store: AppStore

    let response: ParseResponse
    let data: ParseData

    private var images: [String] { data.extractAllImages() }
    private var isImagePost: Bool { data.isImagePost }
    private var isAudioOnly: Bool {
        data.type == "audio" || (data.primaryVideoUrl.isEmpty && data.extractAudioUrl() != nil && images.isEmpty)
    }
    private var videoAspect: CGFloat {
        guard let w = data.width, let h = data.height, w > 0, h > 0 else { return 16.0 / 9.0 }
        let ratio = CGFloat(w) / CGFloat(h)
        return min(max(ratio, 0.6), 2.2)
    }
    private var imageAspect: CGFloat {
        guard let w = data.width, let h = data.height, w > 0, h > 0 else { return 0.82 }
        let ratio = CGFloat(w) / CGFloat(h)
        return min(max(ratio, 0.62), 1.6)
    }
    private var activeURL: String {
        store.activeVideoUrl.isEmpty ? data.primaryVideoUrl : store.activeVideoUrl
    }

    var body: some View {
        CardBox(padding: 13) {
            VStack(alignment: .leading, spacing: 12) {
                header

                if isImagePost {
                    ImagePager(images: images, liveVideos: data.alignedLiveVideos(), aspect: imageAspect)
                } else if isAudioOnly {
                    AudioPlayCard(
                        title: data.getEffectiveMusic()?.title ?? data.title ?? "背景原声音乐",
                        subtitle: data.author?.name ?? "原声音频",
                        cover: data.cover ?? "",
                        url: data.extractAudioUrl() ?? ""
                    )
                } else if !activeURL.isEmpty {
                    VideoPlayerBox(
                        url: activeURL,
                        cover: data.cover ?? "",
                        aspect: videoAspect,
                        title: data.title ?? "",
                        copyText: activeURL,
                        shareItems: {
                            [URL(string: activeURL ?? "")].compactMap { $0 }
                        },
                        onDownload: {
                            store.downloadVideo(url: activeURL, title: data.title ?? "video")
                        },
                        autoFullScreen: store.autoFullScreenPlayback
                    )
                }

                titleBlock
                if isImagePost { AlbumButton(links: images) }
                else if !isAudioOnly && !activeURL.isEmpty {
                    Button("制作实况照片", systemImage: "livephoto") { editLive = true }
                        .buttonStyle(.glass).sheet(isPresented: $editLive) { LiveEditor(link: activeURL) }
                }

                if data.videoBackup.count > 1 && !isImagePost && !isAudioOnly {
                    Divider().background(Theme.stroke)
                    QualitySelector(
                        items: data.videoBackup,
                        activeLabel: store.activeQuality
                    ) { item in
                        store.selectQuality(item)
                        store.showToast("已切换至 \(item.title)")
                    }
                }

                Divider().background(Theme.stroke)

                actionGrid

                if let music = data.getEffectiveMusic(), !isAudioOnly {
                    musicRow(music)
                }
            }
        }
    }

    private var header: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                PlatformBadge(platform: response.platform ?? SupportedPlatforms.detect(data.url ?? ""))
                if data.isLive {
                    InfoChip(icon: "livephoto.play", text: "实况动图", tint: Theme.coral)
                } else {
                    InfoChip(icon: "film", text: data.primaryQuality)
                }
                if !Fmt.duration(data.duration).isEmpty {
                    InfoChip(icon: "clock", text: Fmt.duration(data.duration))
                }
                let sizeText = data.sizeLabel ?? Fmt.size(data.size)
                if !sizeText.isEmpty {
                    InfoChip(icon: "internaldrive", text: sizeText)
                }
            }
            .padding(.vertical, 1)
        }
    }

    private var titleBlock: some View {
        VStack(alignment: .leading, spacing: 9) {
            Text(data.title ?? data.desc ?? "未命名作品")
                .font(.system(size: 14.5, weight: .semibold))
                .foregroundColor(Theme.textPrimary)
                .lineLimit(4)
                .fixedSize(horizontal: false, vertical: true)

            CreatorLink(creator: data.creator, source: store.parsedLink)
            if let time = data.publishTime { Text(time).font(.caption).foregroundStyle(.secondary) }
            // 互动数据单独一行，避免与作者挤在一起
            if data.statistics != nil {
                StatsRow(stats: data.statistics)
            }
        }
    }

    private var actionGrid: some View {
        let columns = [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)]
        return LazyVGrid(columns: columns, spacing: 8) {
            if isImagePost {
                ActionTile(icon: "square.and.arrow.down", title: "下载图片", subtitle: "\(images.count) 张", tint: Theme.primary) {
                    store.downloadAllImages(urls: images, title: data.title ?? "图集")
                }
                if data.isLive {
                    ActionTile(icon: "livephoto.play", title: "下载动图", subtitle: "\(data.liveVideoList().count) 个", tint: Theme.coral) {
                        store.downloadLivePhotos(urls: data.liveVideoList(), title: data.title ?? "动图")
                    }
                    ActionTile(icon: "livephoto", title: "存实况", subtitle: "到相册", tint: Theme.green) {
                        store.saveLivePhotosToAlbum(pairs: data.livePhoto)
                    }
                }
                ActionTile(icon: "doc.on.doc", title: "复制图集", subtitle: "全部直链", tint: Theme.indigo) {
                    Clipboard.copy(images.joined(separator: "\n"))
                    store.showToast("已复制 \(images.count) 条图片直链")
                }
            } else if isAudioOnly {
                ActionTile(icon: "square.and.arrow.down", title: "下载音频", subtitle: "原声", tint: Theme.amber) {
                    store.downloadAudio(url: data.extractAudioUrl() ?? "", title: data.title ?? "音频")
                }
                ActionTile(icon: "doc.on.doc", title: "复制直链", subtitle: "音频地址", tint: Theme.indigo) {
                    Clipboard.copy(data.extractAudioUrl() ?? "")
                    store.showToast("音频直链已复制")
                }
            } else {
                ActionTile(icon: "square.and.arrow.down", title: "下载视频", subtitle: "无水印", tint: Theme.primary) {
                    store.downloadVideo(url: activeURL, title: data.title ?? "video")
                }
                ActionTile(icon: "doc.on.doc", title: "复制直链", subtitle: "视频地址", tint: Theme.indigo) {
                    Clipboard.copy(activeURL)
                    store.showToast("无水印直链已复制")
                }
                if !images.isEmpty {
                    ActionTile(icon: "photo.stack", title: "下载封面", subtitle: "首图", tint: Theme.purple) {
                        store.downloadImage(url: images.first ?? "", title: data.title ?? "cover")
                    }
                }
            }

            ActionTile(icon: "square.and.arrow.up", title: "分享", subtitle: "系统面板", tint: Theme.green) {
                var items: [Any] = []
                if isImagePost {
                    items = images
                } else {
                    let shareURL = isAudioOnly ? (data.extractAudioUrl() ?? "") : activeURL
                    if let url = URL(string: shareURL) { items = [url] }
                }
                if !items.isEmpty { store.share(items) }
            }

            ActionTile(icon: "text.alignleft", title: "复制文案", subtitle: "标题作者", tint: Theme.textSecondary) {
                let text = "\(data.title ?? "")\n作者：\(data.author?.name ?? "佚名")\n\(data.desc ?? "")"
                Clipboard.copy(text)
                store.showToast("文案信息已复制")
            }
        }
    }

    private func musicRow(_ music: MusicInfo) -> some View {
        MusicRowView(
            music: music,
            title: data.title,
            author: data.author?.name,
            cover: data.cover,
            platform: response.platform ?? SupportedPlatforms.detect(data.url ?? ""),
            onDownload: { url in
                store.downloadAudio(url: url, title: music.title ?? data.title ?? "音频")
                store.saveAudioMaterial(
                    title: music.title ?? data.title ?? "背景原声音乐",
                    author: music.author ?? data.author?.name ?? "佚名",
                    audioUrl: url,
                    coverUrl: data.cover ?? "",
                    platform: response.platform ?? SupportedPlatforms.detect(data.url ?? ""),
                    originalInput: store.inputText
                )
            }
        )
    }
}

// MARK: - 小行动块

struct ActionTile: View {
    let icon: String
    let title: String
    let subtitle: String
    var tint: Color = Theme.primary
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(alignment: .leading, spacing: 4) {
                Image(systemName: icon)
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(tint)
                Text(title)
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundColor(Theme.textPrimary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                Text(subtitle)
                    .font(.system(size: 9))
                    .foregroundColor(Theme.textTertiary)
                    .lineLimit(1)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 9)
            .frame(maxWidth: .infinity, alignment: .leading)
            .glassEffect(.regular.tint(tint.opacity(0.08)).interactive(), in: .capsule)
        }
        .buttonStyle(PlainButtonStyle())
    }
}

// MARK: - 解析记录行

struct RecentRow: View {
    @EnvironmentObject private var store: AppStore
    let item: HistoryItem

    var body: some View {
        CardBox(padding: 9) {
            HStack(spacing: 10) {
                ZStack {
                    RemoteImage(url: item.coverUrl, contentMode: .fill)
                        .frame(width: 58, height: 58)
                        .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
                    Image(systemName: item.mediaType == "audio" ? "music.note" : (item.isImageMedia ? "photo.stack" : "play.fill"))
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(.white)
                        .padding(5)
                        .background(Color.black.opacity(0.45))
                        .clipShape(Circle())
                }
                .frame(width: 58, height: 58)
                .clipped()
                .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))

                VStack(alignment: .leading, spacing: 4) {
                    Text(item.displayTitle)
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundColor(Theme.textPrimary)
                        .lineLimit(2)
                    HStack(spacing: 5) {
                        PlatformBadge(platform: item.platform)
                        Text(item.typeLabel)
                            .font(.system(size: 9))
                            .foregroundColor(Theme.textTertiary)
                        Text(Fmt.relative(item.timestamp))
                            .font(.system(size: 9))
                            .foregroundColor(Theme.textTertiary)
                    }
                }

                Spacer(minLength: 0)

                VStack(spacing: 7) {
                    Button {
                        store.loadHistoryItem(item)
                    } label: {
                        Image(systemName: "arrow.clockwise")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(Theme.primary)
                            .frame(width: 26, height: 26)
                            .background(Theme.primary.opacity(0.10))
                            .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))
                    }
                    .buttonStyle(PlainButtonStyle())

                    Button {
                        Clipboard.copy(item.targetUrl)
                        store.showToast("链接已复制")
                    } label: {
                        Image(systemName: "doc.on.doc")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(Theme.textSecondary)
                            .frame(width: 26, height: 26)
                            .background(Theme.surfaceAlt)
                            .clipShape(RoundedRectangle(cornerRadius: 7, style: .continuous))
                    }
                    .buttonStyle(PlainButtonStyle())
                }
            }
        }
    }
}


