import SwiftUI
import Photos
import AVFoundation
import CoreImage

struct CoverGlow: View {
    let link: String
    @State private var tint = Color.clear
    @Environment(\.accessibilityReduceTransparency) var reduced
    var body: some View {
        LinearGradient(colors: [tint.opacity(reduced ? 0 : 0.43), .clear], startPoint: .top, endPoint: .bottom)
            .allowsHitTesting(false)
            .task(id: link) {
                tint = .clear
                guard !reduced, let url = URL(string: link), !link.isEmpty,
                      let (bytes, _) = try? await URLSession.shared.data(from: url),
                      let image = CIImage(data: bytes),
                      let filter = CIFilter(name: "CIAreaAverage", parameters: [kCIInputImageKey: image, kCIInputExtentKey: CIVector(cgRect: image.extent)]),
                      let output = filter.outputImage, !Task.isCancelled else { return }
                var rgba = [UInt8](repeating: 0, count: 4)
                CIContext().render(output, toBitmap: &rgba, rowBytes: 4, bounds: CGRect(x: 0, y: 0, width: 1, height: 1), format: .RGBA8, colorSpace: CGColorSpaceCreateDeviceRGB())
                tint = Color(red: Double(rgba[0])/255, green: Double(rgba[1])/255, blue: Double(rgba[2])/255)
            }
    }
}

struct CreatorLink: View {
    let creator: Creator?
    let source: String
    @Namespace private var transition
    @Environment(\.accessibilityReduceMotion) private var reduced
    var body: some View {
        if SupportedPlatforms.detect(source) == "douyin" || creator?.id.isEmpty == false {
            NavigationLink {
                if reduced { AuthorBrowser(seed: creator, source: source) }
                else { AuthorBrowser(seed: creator, source: source).navigationTransition(.zoom(sourceID: "avatar", in: transition)) }
            } label: {
                HStack {
                    identity
                    Spacer()
                    Image(systemName: "chevron.right").font(.caption)
                }.contentShape(Rectangle())
            }.buttonStyle(.plain).matchedTransitionSource(id: "avatar", in: transition)
        } else { identity }
    }
    private var identity: some View {
        HStack {
            if let avatar = creator?.avatar, !avatar.isEmpty {
                RemoteImage(url: avatar).frame(width: 46, height: 46).clipShape(Circle())
            } else { Image(systemName: "person.crop.circle.fill").font(.largeTitle).foregroundStyle(.secondary) }
            Text(creator?.name ?? "作者").font(.headline).lineLimit(1)
        }
    }
}

struct TransferCenter: View {
    @EnvironmentObject var manager: DownloadManager
    @State private var files = DownloadManager.savedFiles()
    @State private var error = ""
    var body: some View {
        List {
            if !manager.items.isEmpty {
                Section {
                    Button { manager.isVisible = true } label: {
                        VStack(alignment: .leading) {
                            Text(manager.title).bold()
                            ProgressView(value: manager.overall)
                            Text("\(manager.items.filter { $0.status == .done }.count) / \(manager.items.count) 已完成 · 查看任务").font(.caption)
                        }
                    }
                    if manager.finished && manager.items.contains(where: { $0.status == .failed }) {
                        Button("继续或重试") { manager.retryFailures() }
                    }
                }
            }
            Section("已下载 · \(files.count)") {
                ForEach(files, id: \.self) { file in
                    ShareLink(item: file) {
                        Label(file.lastPathComponent, systemImage: "square.and.arrow.up").lineLimit(2)
                    }.swipeActions {
                        Button("删除", role: .destructive) {
                            do { try FileManager.default.removeItem(at: file); reload() }
                            catch { self.error = error.localizedDescription }
                        }
                    }
                }
                if files.isEmpty { ContentUnavailableView("暂无文件", systemImage: "arrow.down.circle") }
            }
        }.scrollContentBackground(.hidden).onAppear { reload() }
        .onChange(of: manager.items.filter { $0.status == .done }.count) { reload() }
        .alert("删除失败", isPresented: Binding(get: { !error.isEmpty }, set: { _ in error = "" })) { Button("好") {} } message: { Text(error) }
    }
    private func reload() { files = DownloadManager.savedFiles() }
}

struct AlbumButton: View {
    var links: [String]
    @State private var progress = ""
    @State private var result = ""
    var body: some View {
        Button(progress.isEmpty ? "存入相册" : progress, systemImage: "photo.stack") {
            let urls = links
            Task {
                progress = "准备中"
                defer { progress = "" }
                guard await PHPhotoLibrary.requestAuthorization(for: .addOnly) == .authorized else { result = "请在设置里允许添加照片"; return }
                var count = 0
                for (i, link) in urls.enumerated() {
                    progress = "\(i+1)/\(urls.count)"
                    do {
                        let file = try await DownloadManager.tempDownload(link, ext: "jpg")
                        defer { try? FileManager.default.removeItem(at: file) }
                        guard let image = UIImage(contentsOfFile: file.path) else { continue }
                        try await PHPhotoLibrary.shared().performChanges { PHAssetChangeRequest.creationRequestForAsset(from: image) }
                        count += 1
                    } catch { continue }
                }
                result = "已保存 \(count)/\(urls.count) 张图片"
            }
        }.disabled(!progress.isEmpty || links.isEmpty).buttonStyle(.glass)
        .alert(result, isPresented: Binding(get: { !result.isEmpty }, set: { _ in result = "" })) { Button("好") {} }
    }
}

struct LiveEditor: View {
    let link: String
    @Environment(\.dismiss) var dismiss
    @State private var file: URL?
    @State private var duration = 0.0
    @State private var start = 0.0
    @State private var length = 3.0
    @State private var cover = 0.5
    @State private var preview: UIImage?
    @State private var message = ""
    @State private var saving = false
    private var frame: Double { start + cover * length }
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    if let preview { Image(uiImage: preview).resizable().scaledToFit().frame(maxHeight: 320).clipShape(.rect(cornerRadius: 22)) }
                    if duration > 0 {
                        Text(String(format: "片段 %.2f – %.2f 秒  ·  封面 %.2f 秒", start, start + length, frame)).monospacedDigit()
                        if duration > length { Text("起点"); Slider(value: $start, in: 0...(duration-length)) }
                        if duration > 1 {
                            Text("时长")
                            Slider(value: Binding(get: { length }, set: { length = $0; start = min(start, duration - length) }), in: 1...min(3, duration))
                        }
                        Text("封面帧")
                        Slider(value: $cover, in: 0.05...0.95)
                        Button(saving ? "合成中…" : "保存实况照片") { save() }.buttonStyle(.glassProminent)
                    } else if message.isEmpty { ProgressView("正在获取视频") }
                    Text(message).font(.footnote)
                }.padding().disabled(saving)
            }.navigationTitle("制作实况").navigationBarTitleDisplayMode(.inline)
            .toolbar { Button("关闭") { dismiss() }.disabled(saving) }
        }.interactiveDismissDisabled(saving)
        .task {
            do {
                let local = try await DownloadManager.tempDownload(link, ext: "mp4")
                if Task.isCancelled { try? FileManager.default.removeItem(at: local); return }
                file = local
                let time = try await AVURLAsset(url: local).load(.duration)
                guard time.seconds.isFinite, time.seconds > 0.2 else { throw APIError.message("视频过短") }
                length = min(3, time.seconds)
                duration = time.seconds
            } catch { message = error.localizedDescription }
        }.task(id: frame) {
            guard let file, duration > 0 else { return }
            let generator = AVAssetImageGenerator(asset: AVURLAsset(url: file))
            generator.appliesPreferredTrackTransform = true
            generator.maximumSize = CGSize(width: 800, height: 800)
            generator.requestedTimeToleranceAfter = .zero
            generator.requestedTimeToleranceBefore = .zero
            if let image = try? await generator.image(at: CMTime(seconds: frame, preferredTimescale: 600)), !Task.isCancelled { preview = UIImage(cgImage: image.image) }
        }.onDisappear { if let file { try? FileManager.default.removeItem(at: file) } }
    }
    private func save() {
        guard let file else { return }
        saving = true
        Task {
            defer { saving = false }
            let out = URL.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".mov")
            defer { try? FileManager.default.removeItem(at: out) }
            do {
                guard let export = AVAssetExportSession(asset: AVURLAsset(url: file), presetName: AVAssetExportPresetHighestQuality) else { throw APIError.message("视频无法裁切") }
                export.timeRange = CMTimeRange(start: CMTime(seconds: start, preferredTimescale: 600), duration: CMTime(seconds: length, preferredTimescale: 600))
                try await export.export(to: out, as: .mov)
                try await LivePhotoMaker.saveLivePhoto(fromVideo: out, keyTime: cover * length)
                message = "实况照片已保存到相册"
            } catch { message = error.localizedDescription }
        }
    }
}
