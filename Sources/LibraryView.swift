import SwiftUI

struct LibraryView: View {

    @EnvironmentObject private var store: AppStore

    private let tabs = ["全部", "视频", "图集", "音乐", "收藏"]
    private let platformFilters: [(String?, String)] = [
        (nil, "全部平台"),
        ("douyin", "抖音"),
        ("bilibili", "B站"),
        ("kuaishou", "快手"),
        ("xiaohongshu", "小红书"),
        ("music", "音乐库"),
        ("tiktok", "TikTok")
    ]

    @State private var detailItem: HistoryItem?

    @State private var confirmClear = false
    @AppStorage("gridCount") private var columns = 3
    @State private var selecting = false
    @State private var selected = Set<UUID>()
    @State private var width: CGFloat = 0
    @State private var frames = [UUID:CGRect]()
    @State private var group = 0
    private var groups: [String:[HistoryItem]] {
        Dictionary(grouping: store.filteredHistory) { item in
            if group == 1 { return item.platformName }
            if group == 2 { return item.typeLabel }
            return String(item.timestamp.ISO8601Format().prefix(10))
        }
    }
    private var chosen: [HistoryItem] { store.filteredHistory.filter { selected.contains($0.id) } }
    private func cell(_ item: HistoryItem) -> some View {
        Button {
            if selecting {
                if !selected.insert(item.id).inserted { selected.remove(item.id) }
            } else { detailItem = item }
        } label: {
            Color.secondary.opacity(0.12).aspectRatio(0.84, contentMode: .fit)
                .overlay { RemoteImage(url: item.coverUrl) }
                .clipped()
                .overlay(alignment: .bottomLeading) {
                    Text(item.typeLabel).font(.caption2.bold()).padding(5).glassEffect().padding(5)
                }.overlay(alignment: .topTrailing) {
                    if selecting { Image(systemName: selected.contains(item.id) ? "checkmark.circle.fill" : "circle").foregroundStyle(.white, .blue).padding(5) }
                    else if item.isFavorite { Image(systemName: "heart.fill").foregroundStyle(.white).shadow(radius: 2).padding(5) }
                }
                .clipShape(.rect(cornerRadius: 9))
                .background {
                    GeometryReader { geo in
                        Color.clear.preference(key: TileFrames.self, value: [item.id:geo.frame(in: .named("library"))])
                    }
                }
        }.buttonStyle(.plain)
        .contextMenu {
            Button(item.isFavorite ? "取消收藏" : "收藏") { store.toggleFavorite(item) }
            Button("删除", role: .destructive) { store.delete(item) }
        }
        .accessibilityLabel(item.displayTitle)
    }
    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 12) {
                Picker("分类", selection: $store.libraryTab) {
                    ForEach(tabs.indices, id: \.self) { i in Text(tabs[i]).tag(i) }
                }.pickerStyle(.segmented)
                platformBar
                if store.filteredHistory.isEmpty { ContentUnavailableView("暂无匹配素材", systemImage: "photo.stack") }
                let sections = groups
                ForEach(sections.keys.sorted(by: >), id: \.self) { label in
                    Text(label).font(.headline)
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 3), count: min(9, columns + max(0, Int((width - 510) / 175)))), spacing: 3) {
                        ForEach(sections[label] ?? []) { item in cell(item) }
                    }
                }
            }.padding(.horizontal, 10)
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .coordinateSpace(name: "library")
        .onPreferenceChange(TileFrames.self) { frames = $0 }
        .simultaneousGesture(MagnifyGesture().onEnded { value in
            if value.magnification > 1.15 { columns = max(2, columns - 1) }
            if value.magnification < 0.85 { columns = min(5, columns + 1) }
        })
        .simultaneousGesture(DragGesture(minimumDistance: 12, coordinateSpace: .named("library")).onChanged { drag in
            if selecting, let id = frames.first(where: { $0.value.contains(drag.location) })?.key { selected.insert(id) }
        })
        .searchable(text: $store.searchQuery, prompt: "标题、作者或平台")
        .toolbar {
            Button(selecting ? "取消" : "选择") { selecting.toggle(); selected.removeAll() }
            Menu {
                NavigationLink("收藏作者") { FavoriteAuthors() }
                Picker("分组", selection: $group) {
                    Text("日期").tag(0)
                    Text("平台").tag(1)
                    Text("类型").tag(2)
                }
                Button("清空记录", role: .destructive) { confirmClear = true }
            } label: { Image(systemName: "ellipsis") }
        }
        .safeAreaInset(edge: .bottom) {
            if selecting {
                HStack {
                    Button("全选") { selected = Set(store.filteredHistory.map(\.id)) }
                    Spacer()
                    Button("收藏 (\(chosen.count))") {
                        for item in chosen where !item.isFavorite { store.toggleFavorite(item) }
                        selecting = false
                        selected.removeAll()
                    }
                    AlbumButton(links: chosen.filter { $0.isImageMedia }.flatMap(\.imageList))
                }.padding(10).glassEffect().padding(.horizontal)
            }
        }
        .confirmationDialog("清空素材记录？", isPresented: $confirmClear, titleVisibility: .visible) {
            Button("清空", role: .destructive) { store.clearHistory() }
        }
        .onChange(of: store.parseRootID) { detailItem = nil }
        .fullScreenCover(item: $detailItem) { item in NavigationStack { LibraryDetailSheet(item: item) } }
    }
    private var platformBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                ForEach(Array(platformFilters.enumerated()), id: \.offset) { pair in
                    let key = pair.element.0
                    let selected = store.platformFilter == key
                    Button {
                        store.platformFilter = selected ? nil : key
                    } label: {
                        Text(pair.element.1)
                            .font(.system(size: 10.5, weight: selected ? .bold : .medium))
                            .foregroundColor(selected ? .white : Theme.textSecondary)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 5.5)
                            .background(
                                Capsule().fill(selected ? AnyShapeStyle(Theme.primary) : AnyShapeStyle(Theme.surface))
                            )
                            .overlay(Capsule().stroke(selected ? Color.clear : Theme.stroke, lineWidth: 1))
                    }
                    .buttonStyle(PlainButtonStyle())
                }
            }
        }
    }

}

struct LibraryDetailSheet: View {

    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss

    let item: HistoryItem

    var body: some View {
        VStack(spacing: 0) {
            header
            ScrollView(showsIndicators: false) {
                VStack(spacing: 13) {
                    media
                    infoBlock
                    actions
                    Color.clear.frame(height: 10)
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
        }
        .background(Color.clear)
    }

    /// 顶部栏：拖动条 + 标题 + 关闭，独立于媒体区，避免与播放器全屏按钮叠加
    private var header: some View {
        ZStack {
            VStack(spacing: 8) {
                Capsule()
                    .fill(Theme.textTertiary.opacity(0.35))
                    .frame(width: 34, height: 4)
                    .padding(.top, 8)

                Text(item.displayTitle)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(Theme.textPrimary)
                    .lineLimit(1)
                    .padding(.horizontal, 52)
            }

            HStack {
                Spacer()
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(Theme.textSecondary)
                        .frame(width: 30, height: 30)
                        .background(Theme.surfaceAlt)
                        .clipShape(Circle())
                }
                .buttonStyle(PlainButtonStyle())
                .padding(.trailing, 14)
            }
        }
        .padding(.bottom, 8)
    }

    @ViewBuilder
    private var media: some View {
        if item.mediaType == "audio" {
            CardBox(padding: 14) {
                AudioPlayCard(
                    title: item.displayTitle,
                    subtitle: item.displayAuthor,
                    cover: item.coverUrl,
                    url: item.audioUrl
                )
            }
        } else if item.isImageMedia && !item.imageList.isEmpty {
            ImagePager(images: item.imageList, liveVideos: item.liveVideos ?? [], aspect: 0.82)
        } else if !item.videoUrl.isEmpty {
            VideoPlayerBox(
                url: item.videoUrl,
                cover: item.coverUrl,
                title: item.displayTitle,
                copyText: item.videoUrl,
                shareItems: {
                    [item.videoUrl.secureURL].compactMap { $0 }
                },
                onDownload: {
                    store.downloadVideo(url: item.videoUrl, title: item.displayTitle)
                },
                autoFullScreen: store.autoFullScreenPlayback
            )
        } else if !item.coverUrl.isEmpty {
            RemoteImage(url: item.coverUrl, contentMode: .fit)
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
    }

    private var infoBlock: some View {
        CardBox(padding: 14) {
            VStack(alignment: .leading, spacing: 9) {
                HStack(spacing: 6) {
                    PlatformBadge(platform: item.platform)
                    InfoChip(icon: item.isFavorite ? "star.fill" : "star", text: item.quality.isEmpty ? "原画" : item.quality)
                    if !Fmt.duration(item.duration).isEmpty {
                        InfoChip(icon: "clock", text: Fmt.duration(item.duration))
                    }
                    Spacer(minLength: 4)
                    Text(Fmt.relative(item.timestamp))
                        .font(.system(size: 9.5))
                        .foregroundColor(Theme.textTertiary)
                        .lineLimit(1)
                        .fixedSize()
                }

                Text(item.displayTitle)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(Theme.textPrimary)
                    .fixedSize(horizontal: false, vertical: true)

                CreatorLink(creator: item.creator ?? Creator(id: "", name: item.displayAuthor, avatar: item.authorAvatar, bio: ""), source: item.targetUrl)
                if item.isImageMedia { AlbumButton(links: item.imageList) }
                if !item.sizeLabel.isEmpty { Text(item.sizeLabel).font(.caption) }
                if !item.desc.isEmpty {
                    Text(item.desc)
                        .font(.system(size: 10.5))
                        .foregroundColor(Theme.textSecondary)
                        .lineLimit(3)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }

    private var actions: some View {
        CardBox(padding: 12) {
            VStack(spacing: 9) {
                HStack(spacing: 8) {
                    Button {
                        download()
                    } label: {
                        HStack(spacing: 5) {
                            Image(systemName: "square.and.arrow.down").font(.system(size: 11, weight: .bold))
                            Text(downloadTitle).font(.system(size: 12.5, weight: .bold))
                        }
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 42)
                        .background(Theme.primaryGradient)
                        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                    }
                    .buttonStyle(PlainButtonStyle())

                    Button {
                        store.toggleFavorite(item)
                    } label: {
                        Image(systemName: item.isFavorite ? "star.fill" : "star")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundColor(item.isFavorite ? Theme.amber : Theme.textSecondary)
                            .frame(width: 44, height: 42)
                            .background(Theme.surfaceAlt)
                            .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                    }
                    .buttonStyle(PlainButtonStyle())
                }

                HStack(spacing: 8) {
                    smallButton(icon: "doc.on.doc", title: "复制直链") {
                        Clipboard.copy(item.mediaType == "audio" ? item.audioUrl : (item.isImageMedia ? item.imageList.first ?? "" : item.videoUrl))
                        store.showToast("直链已复制")
                    }
                    smallButton(icon: "square.and.arrow.up", title: "分享") {
                        var items: [Any] = []
                        if item.mediaType == "audio", let u = item.audioUrl.secureURL {
                            items = [u]
                        } else if item.isImageMedia {
                            items = item.imageList
                        } else if let u = item.videoUrl.secureURL {
                            items = [u]
                        }
                        if !items.isEmpty { store.share(items) }
                    }
                    smallButton(icon: "arrow.clockwise", title: "重新解析") {
                        dismiss()
                        store.loadHistoryItem(item)
                    }
                }

                if !livePairs.isEmpty {
                    HStack(spacing: 8) {
                        smallButton(icon: "livephoto", title: "存实况到相册") {
                            store.saveLivePhotosToAlbum(pairs: livePairs)
                        }
                        smallButton(icon: "square.and.arrow.down", title: "下载动图") {
                            store.downloadLivePhotos(urls: item.liveVideoList, title: item.displayTitle)
                        }
                    }
                }
            }
        }
    }

    private var downloadTitle: String {
        if item.mediaType == "audio" { return "下载音频" }
        if item.isLiveMedia { return "下载动图" }
        if item.isImageMedia { return "下载全部图片" }
        return "下载无水印视频"
    }

    private var livePairs: [LivePhotoItem] {
        let imgs = item.imageList
        let vids = item.liveVideos ?? []
        var out: [LivePhotoItem] = []
        for (index, image) in imgs.enumerated() where index < vids.count && !vids[index].isEmpty {
            out.append(LivePhotoItem(image: image, video: vids[index]))
        }
        return out
    }

    private func download() {
        if item.mediaType == "audio" {
            store.downloadAudio(url: item.audioUrl, title: item.displayTitle)
        } else if item.isLiveMedia {
            store.downloadLivePhotos(urls: item.liveVideoList, title: item.displayTitle)
        } else if item.isImageMedia {
            store.downloadAllImages(urls: item.imageList, title: item.displayTitle)
        } else {
            store.downloadVideo(url: item.videoUrl, title: item.displayTitle)
        }
    }

    private func smallButton(icon: String, title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Image(systemName: icon).font(.system(size: 10, weight: .semibold))
                Text(title).font(.system(size: 10.5, weight: .medium))
            }
            .foregroundColor(Theme.textSecondary)
            .frame(maxWidth: .infinity)
            .frame(height: 34)
            .background(Theme.surfaceAlt)
            .clipShape(RoundedRectangle(cornerRadius: 9, style: .continuous))
        }
        .buttonStyle(PlainButtonStyle())
    }
}


private struct TileFrames: PreferenceKey {
    static let defaultValue: [UUID:CGRect] = [:]
    static func reduce(value: inout [UUID:CGRect], nextValue: () -> [UUID:CGRect]) {
        value.merge(nextValue(), uniquingKeysWith: { _, new in new })
    }
}
