import ActivityKit
import Foundation
import SwiftUI
import UIKit
import Photos
import AVFoundation

// MARK: - 错误

enum APIError: LocalizedError {
    case message(String)
    case transport(String)

    var errorDescription: String? {
        switch self {
        case .message(let m): return m
        case .transport(let m): return m
        }
    }
}

// MARK: - 接口客户端

struct APIClient {

    static let base = "https://api-new.ifphp.com"
    /// 方法 B：直接读取本仓库的 Release（公开仓库，无需 token）
    static let releaseAPI = "https://api.github.com/repos/yr123466/VideoParse-iOS/releases/latest"
    static let releasePage = "https://github.com/yr123466/VideoParse-iOS/releases/latest"

    static let userAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1 VideoParse/1.0"
    static let mediaUserAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"

    private static func makeRequest(_ url: URL, key: String?, accept: String) -> URLRequest {
        var req = URLRequest(url: url)
        req.timeoutInterval = 25
        req.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        req.setValue(accept, forHTTPHeaderField: "Accept")
        if let key = key, !key.isEmpty {
            req.setValue(key, forHTTPHeaderField: "X-API-Key")
        }
        return req
    }

    static func parse(url: String, key: String, original: Bool = false) async throws -> ParseResponse {
        if original { return ParseResponse(json: try await requestOriginal(url, key, true)) }
        let result = try await OpenMedia.resolve(url) {
            try await requestOriginal(url, key, false)
        }
        return ParseResponse(json: result)
    }

    private static func requestOriginal(_ url: String, _ key: String, _ original: Bool) async throws -> [String:Any] {
        guard !key.isEmpty else { throw APIError.message("请配置个人密钥") }
        guard var comps = URLComponents(string: base + (original ? "/api/dyjx" : "/api/svparse")) else {
            throw APIError.message("接口地址异常")
        }
        comps.queryItems = [
            URLQueryItem(name: "url", value: url)
        ]
        guard let finalURL = comps.url else { throw APIError.message("接口地址异常") }

        let req = makeRequest(finalURL, key: key, accept: "application/json")
        do {
            let (data, response) = try await URLSession.shared.data(for: req, delegate: OpenMedia.NoRedirect())
            guard let http = response as? HTTPURLResponse else {
                throw APIError.message("网络响应异常")
            }
            guard (200..<300).contains(http.statusCode) else {
                throw APIError.message("服务返回 HTTP \(http.statusCode)，请稍后重试")
            }
            guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
                throw APIError.message("返回数据格式异常，请稍后重试")
            }
            return obj
        } catch let err as APIError {
            throw err
        } catch {
            throw APIError.transport("网络请求失败：\(error.localizedDescription)")
        }
    }

    static func status() async throws -> (latency: Int, body: String) {
        guard let url = URL(string: base + "/system-api/market/apis/5") else {
            throw APIError.message("接口地址异常")
        }
        let req = makeRequest(url, key: nil, accept: "application/json")
        let start = Date()
        do {
            let (data, response) = try await URLSession.shared.data(for: req)
            let latency = Int(Date().timeIntervalSince(start) * 1000)
            guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
                throw APIError.message("节点返回异常状态")
            }
            return (latency, String(data: data, encoding: .utf8) ?? "")
        } catch let err as APIError {
            throw err
        } catch {
            let latency = Int(Date().timeIntervalSince(start) * 1000)
            throw APIError.transport("连接超时或失败 (\(latency)ms)：\(error.localizedDescription)")
        }
    }

    /// 国内加速镜像前缀（GitHub API 直连不稳定时使用）
    static let mirrorPrefix = "https://gh-proxy.com/"

    static func checkUpdate(useMirror: Bool = false) async throws -> AppUpdateInfo? {
        let endpoint = useMirror ? mirrorPrefix + releaseAPI : releaseAPI
        guard let url = URL(string: endpoint) else { return nil }
        var req = URLRequest(url: url)
        req.timeoutInterval = 18
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        req.setValue("no-cache", forHTTPHeaderField: "Cache-Control")
        do {
            let (data, response) = try await URLSession.shared.data(for: req)
            if let http = response as? HTTPURLResponse, http.statusCode == 404 {
                return nil   // 还没有发布过 Release
            }
            guard let obj = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else {
                return nil
            }
            let info = AppUpdateInfo(json: obj)
            return info.version.isEmpty ? nil : info
        } catch {
            throw APIError.transport("检查更新失败：\(error.localizedDescription)")
        }
    }
}

// MARK: - 下载模型

enum DownloadStatus: String, Codable {
    case pending
    case downloading
    case done
    case failed

    var label: String {
        switch self {
        case .pending: return "等待中"
        case .downloading: return "下载中"
        case .done: return "已完成"
        case .failed: return "失败"
        }
    }
}

struct DownloadItem: Identifiable, Codable {
    var id: UUID = UUID()
    var name: String
    var progress: Double = 0
    var status: DownloadStatus = .pending
    var savedURL: URL?
    var message: String?
    var sourceURL: String
}

struct SharePayload: Identifiable {
    let id = UUID()
    let items: [Any]
}

// MARK: - 下载管理器

final class DownloadManager: NSObject, ObservableObject {

    static let shared = DownloadManager()

    @Published var items: [DownloadItem] = []
    @Published var isVisible = false
    @Published var title = ""
    @Published var overall: Double = 0
    @Published var finished = false
    @Published var sharePayload: SharePayload?
    @Published var closedAutomatically = false

    private var session: URLSession!
    var completion: (() -> Void)?
    private var activity: Activity<Transfer>?
    private var lastUpdate = Date.distantPast
    private var shareID: UUID?
    private static var folder: URL {
        let path = URL.applicationSupportDirectory.appendingPathComponent("Queue")
        try? FileManager.default.createDirectory(at: path, withIntermediateDirectories: true)
        return path
    }
    private func resumeFile(_ id: UUID) -> URL { Self.folder.appendingPathComponent(id.uuidString) }

    override init() {
        super.init()
        let location = Self.folder.appendingPathComponent("tasks.json")
        if let raw = try? Data(contentsOf: location), let saved = try? JSONDecoder().decode([DownloadItem].self, from: raw) {
            items = saved
            title = "下载任务"
            for i in items.indices {
                if let file = items[i].savedURL { items[i].savedURL = Self.downloadDir.appendingPathComponent(file.lastPathComponent) }
            }
            finished = items.allSatisfy { $0.status == .done || $0.status == .failed }
        }
        let cfg = URLSessionConfiguration.background(withIdentifier: "com.videoparse.kxqp.transfers")
        cfg.sessionSendsLaunchEvents = true
        cfg.isDiscretionary = false
        cfg.httpMaximumConnectionsPerHost = 3
        cfg.timeoutIntervalForResource = 86400
        session = URLSession(configuration: cfg, delegate: self, delegateQueue: .main)
        activity = Activity<Transfer>.activities.first
        let original = Set(items.map(\.id))
        session.getAllTasks { tasks in
            let active = Set(tasks.compactMap(\.taskDescription))
            DispatchQueue.main.async {
                for i in self.items.indices where original.contains(self.items[i].id) && self.items[i].status == .downloading && !active.contains(self.items[i].id.uuidString) {
                    self.items[i].status = .failed
                    self.items[i].message = "任务中断，可重试"
                }
                self.refresh()
            }
        }
    }

    private func refresh(progressOnly: Bool = false) {
        let total = items.count
        guard total > 0 else { return }
        let done = items.filter { $0.status == .done }.count
        let failed = items.filter { $0.status == .failed }.count
        let wasFinished = finished
        finished = done + failed == total
        overall = min(1, items.reduce(0.0) { $0 + $1.progress } / Double(total))
        if !progressOnly {
            try? JSONEncoder().encode(items).write(to: Self.folder.appendingPathComponent("tasks.json"), options: .atomic)
        }
        if progressOnly && Date().timeIntervalSince(lastUpdate) < 2 { return }
        lastUpdate = Date()
        let message = finished ? (failed == 0 ? "下载完成" : "有 \(failed) 项未完成") : "正在下载"
        let state = Transfer.ContentState(done: done, count: total, percent: Int(overall * 100), message: message)
        let content = ActivityContent(state: state, staleDate: Date().addingTimeInterval(300))
        if finished {
            if !wasFinished && done > 0 && UIApplication.shared.applicationState == .active && !progressOnly {
                UINotificationFeedbackGenerator().notificationOccurred(failed == 0 ? .success : .warning)
            }
            if let a = activity { Task { await a.end(content, dismissalPolicy: .after(Date().addingTimeInterval(12))) } }
            activity = nil
        } else if let a = activity {
            Task { await a.update(content) }
        } else if ActivityAuthorizationInfo().areActivitiesEnabled && UIApplication.shared.applicationState == .active {
            activity = try? Activity.request(attributes: Transfer(), content: content)
        }
    }

    func retryFailures() {
        for i in items.indices where items[i].status == .failed { start(i) }
        refresh()
    }
    func cancelAll() {
        let ids = Set(items.filter { $0.status == .downloading }.map { $0.id.uuidString })
        session.getAllTasks { tasks in
            for case let task as URLSessionDownloadTask in tasks where ids.contains(task.taskDescription ?? "") {
                guard let id = UUID(uuidString: task.taskDescription ?? "") else { continue }
                let file = self.resumeFile(id)
                task.cancel(byProducingResumeData: { data in
                    if let data { try? data.write(to: file, options: .atomic) }
                })
            }
        }
    }
    func dismiss() {
        isVisible = false
        if finished {
            for item in items { try? FileManager.default.removeItem(at: resumeFile(item.id)) }
            items = []
            try? FileManager.default.removeItem(at: Self.folder.appendingPathComponent("tasks.json"))
        }
    }
    func downloadSingle(url: String, filename: String, title: String, autoShare: Bool = true) {
        let entry = DownloadItem(name: filename, sourceURL: url)
        shareID = autoShare ? entry.id : nil
        runBatch([entry], title: title)
    }

    private func start(_ i: Int) {
        let item = items[i]
        guard let url = item.sourceURL.secureURL else {
            items[i].status = .failed
            items[i].message = "链接无效"
            return
        }
        let file = resumeFile(item.id)
        let task: URLSessionDownloadTask
        if let data = try? Data(contentsOf: file) {
            task = session.downloadTask(withResumeData: data)
            try? FileManager.default.removeItem(at: file)
        } else {
            var request = URLRequest(url: url)
            request.setValue(APIClient.mediaUserAgent, forHTTPHeaderField: "User-Agent")
            OpenMedia.prepareDownload(&request)
            task = session.downloadTask(with: request)
        }
        task.taskDescription = item.id.uuidString
        items[i].status = .downloading
        items[i].message = nil
        task.resume()
    }

    private func runBatch(_ batch: [DownloadItem], title: String) {
        if finished {
            for item in items where item.status == .done { try? FileManager.default.removeItem(at: resumeFile(item.id)) }
            if !items.contains(where: { $0.status == .failed }) { items = [] }
            else { items.removeAll { $0.status == .done } }
        }
        self.title = title
        let first = items.count
        items.append(contentsOf: batch)
        for i in first..<items.count { start(i) }
        refresh()
    }
    // MARK: 目录

    static var downloadDir: URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let dir = docs.appendingPathComponent("VideoParse", isDirectory: true)
        if !FileManager.default.fileExists(atPath: dir.path) {
            try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        }
        return dir
    }

    static func safeName(_ raw: String, maxLength: Int = 40) -> String {
        let invalid = CharacterSet(charactersIn: "/\\:*?\"<>|\n\r\t")
        var out = raw.components(separatedBy: invalid).joined(separator: "_")
        out = out.trimmingCharacters(in: .whitespacesAndNewlines)
        if out.isEmpty { out = "media" }
        if out.count > maxLength { out = String(out.prefix(maxLength)) }
        return out
    }

    /// 下载到临时目录（用于一次性任务，如存实况到相册）
    static func tempDownload(_ urlString: String, ext: String) async throws -> URL {
        guard let url = urlString.secureURL else { throw APIError.message("地址无效") }
        var req = URLRequest(url: url)
        req.setValue(APIClient.mediaUserAgent, forHTTPHeaderField: "User-Agent")
        req.timeoutInterval = 60
        OpenMedia.prepareDownload(&req)
        let (tmp, response) = try await URLSession.shared.download(for: req)
        let length = try tmp.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? 0
        guard let http = response as? HTTPURLResponse, OpenMedia.completeDownload(http, bytes:Int64(length)) else {
            try? FileManager.default.removeItem(at:tmp)
            throw APIError.message("媒体为空或下载不完整，请重新解析后重试")
        }
        let dest = FileManager.default.temporaryDirectory
            .appendingPathComponent("vp_\(UUID().uuidString).\(ext)")
        try? FileManager.default.removeItem(at: dest)
        try FileManager.default.moveItem(at: tmp, to: dest)
        return dest
    }

    static func savedFiles() -> [URL] {
        (try? FileManager.default.contentsOfDirectory(at: downloadDir, includingPropertiesForKeys: [.fileSizeKey, .creationDateKey]))?
            .sorted { a, b in
                let da = (try? a.resourceValues(forKeys: [.creationDateKey]).creationDate) ?? Date.distantPast
                let db = (try? b.resourceValues(forKeys: [.creationDateKey]).creationDate) ?? Date.distantPast
                return da > db
            } ?? []
    }

    func downloadBatch(urls: [String], baseTitle: String, ext: String, title: String, photos: Set<String> = []) {
        guard !urls.isEmpty else { return }
        let safeTitle = Self.safeName(baseTitle)
        let stamp = Int(Date().timeIntervalSince1970)
        var buildItems: [DownloadItem] = []

        for (index, link) in urls.enumerated() {
            let suffix = photos.contains(link) ? "jpg" : ext
            let name = "\(safeTitle)_\(index + 1)_\(stamp).\(suffix)"
            let item = DownloadItem(name: name, sourceURL: link)
            buildItems.append(item)

        }

        runBatch(buildItems, title: title)
    }

    private static func uniqueDestination(_ url: URL) -> URL {
        let fm = FileManager.default
        guard fm.fileExists(atPath: url.path) else { return url }
        let ext = url.pathExtension
        let base = url.deletingPathExtension().lastPathComponent
        let stamp = UUID().uuidString.prefix(8)
        let next = url.deletingLastPathComponent()
            .appendingPathComponent("\(base)_\(stamp)")
            .appendingPathExtension(ext)
        return next
    }

}

extension DownloadManager: URLSessionDownloadDelegate {
    private func index(_ task: URLSessionTask) -> Int? {
        items.firstIndex { $0.id.uuidString == task.taskDescription }
    }
    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didWriteData bytesWritten: Int64, totalBytesWritten: Int64, totalBytesExpectedToWrite expected: Int64) {
        guard let i = index(downloadTask), expected > 0 else { return }
        items[i].progress = min(1, Double(totalBytesWritten) / Double(expected))
        refresh(progressOnly: true)
    }
    func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
        guard let i = index(downloadTask) else { return }
        do {
            let size = try location.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? 0
            guard let response = downloadTask.response as? HTTPURLResponse,
                  OpenMedia.completeDownload(response,bytes:Int64(size)) else { throw URLError(.badServerResponse) }
            let url = Self.uniqueDestination(Self.downloadDir.appendingPathComponent(items[i].name))
            try FileManager.default.moveItem(at: location, to: url)
            items[i].savedURL = url
            items[i].status = .done
            items[i].progress = 1
            if shareID == items[i].id && UIApplication.shared.applicationState == .active && !isVisible {
                sharePayload = SharePayload(items: [url])
            }
        } catch {
            items[i].status = .failed
            items[i].message = error.localizedDescription
        }
        refresh()
    }
    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        guard let i = index(task), let error = error as NSError? else { return }
        if let data = error.userInfo[NSURLSessionDownloadTaskResumeData] as? Data {
            try? data.write(to: resumeFile(items[i].id), options: .atomic)
        }
        items[i].status = .failed
        items[i].message = error.code == NSURLErrorCancelled ? "已暂停，点击重试继续" : error.localizedDescription
        refresh()
    }
    func urlSessionDidFinishEvents(forBackgroundURLSession session: URLSession) {
        let callback = completion
        completion = nil
        callback?()
    }
}

final class TransferDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, handleEventsForBackgroundURLSession identifier: String, completionHandler: @escaping () -> Void) {
        DownloadManager.shared.completion = completionHandler
    }
}

// MARK: - 相册保存

enum PhotoSaver {
    static func save(url: URL, isVideo: Bool) async throws {
        let status = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
        guard status == .authorized || status == .limited else {
            throw APIError.message("未获得相册写入权限，请在设置中允许访问相册")
        }
        do {
            try await PHPhotoLibrary.shared().performChanges {
                if isVideo {
                    PHAssetChangeRequest.creationRequestForAssetFromVideo(atFileURL: url)
                } else {
                    PHAssetChangeRequest.creationRequestForAssetFromImage(atFileURL: url)
                }
            }
        } catch {
            throw APIError.message("保存到相册失败：\(error.localizedDescription)")
        }
    }

    /// 本地把视频转成实况：从视频中取一帧作为静态图，与视频配对写入相册。
    /// 解决接口返回的静态图与视频不匹配导致 PHPhotosErrorDomain 330 的问题。
    static func saveVideoAsLivePhoto(videoURL: URL, at seconds: Double? = nil) async throws {
        let asset = AVURLAsset(url: videoURL)
        let duration = try await asset.load(.duration)
        let total = duration.seconds
        guard total.isFinite, total > 0.05 else {
            throw APIError.message("视频无效，无法转换为实况")
        }

        let generator = AVAssetImageGenerator(asset: asset)
        generator.appliesPreferredTrackTransform = true
        generator.requestedTimeToleranceBefore = .zero
        generator.requestedTimeToleranceAfter = .zero

        // 默认取视频中间帧（实况的关键帧通常在中间）
        let targetSeconds = min(max(seconds ?? total * 0.5, 0.05), max(total - 0.05, 0.05))
        let time = CMTime(seconds: targetSeconds, preferredTimescale: 600)
        let cgImage = try generator.copyCGImage(at: time, actualTime: nil)
        guard let jpeg = UIImage(cgImage: cgImage).jpegData(compressionQuality: 0.95) else {
            throw APIError.message("无法生成实况静态图")
        }

        let imageURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("vp_live_\(UUID().uuidString).jpg")
        try jpeg.write(to: imageURL)
        defer { try? FileManager.default.removeItem(at: imageURL) }

        // 逐级兜底：原视频 -> 去音轨 H.264 -> 去音轨且裁到 3 秒
        do {
            try await saveLivePhoto(image: imageURL, video: videoURL)
            return
        } catch {
            // 继续尝试转码
        }
        do {
            let normalized = try await Self.normalizeVideoForLivePhoto(videoURL)
            defer { try? FileManager.default.removeItem(at: normalized) }
            try await saveLivePhoto(image: imageURL, video: normalized)
            return
        } catch {
            // 继续尝试裁切
        }
        let clipped = try await Self.normalizeVideoForLivePhoto(videoURL, maxDuration: 3.0)
        defer { try? FileManager.default.removeItem(at: clipped) }
        try await saveLivePhoto(image: imageURL, video: clipped)
    }

    /// 把任意视频转成 Photos 实况可接受的 MP4：
    /// 只保留视频轨（去掉音轨，Photos 对实况配对视频不接受音轨），保留方向。
    /// maxDuration 可限制时长（实况标准约 3 秒），用于二次兜底。
    static func normalizeVideoForLivePhoto(_ videoURL: URL, maxDuration: Double? = nil) async throws -> URL {
        let asset = AVURLAsset(url: videoURL)
        let duration = try await asset.load(.duration)
        let videoTracks = try await asset.loadTracks(withMediaType: .video)
        guard let sourceTrack = videoTracks.first else {
            throw APIError.message("视频没有画面轨道")
        }

        let composition = AVMutableComposition()
        guard let compTrack = composition.addMutableTrack(
            withMediaType: .video,
            preferredTrackID: kCMPersistentTrackID_Invalid
        ) else {
            throw APIError.message("无法转码视频")
        }
        compTrack.preferredTransform = try await sourceTrack.load(.preferredTransform)

        var range = CMTimeRange(start: .zero, duration: duration)
        if let limit = maxDuration, duration.seconds > limit {
            range = CMTimeRange(start: .zero, duration: CMTime(seconds: limit, preferredTimescale: 600))
        }
        try compTrack.insertTimeRange(range, of: sourceTrack, at: .zero)

        guard let session = AVAssetExportSession(asset: composition, presetName: AVAssetExportPresetHighestQuality) else {
            throw APIError.message("无法转码视频")
        }
        let outURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("vp_norm_\(UUID().uuidString).mp4")
        try? FileManager.default.removeItem(at: outURL)
        session.outputURL = outURL
        session.outputFileType = .mp4
        session.shouldOptimizeForNetworkUse = true
        await session.export()
        guard session.status == .completed, FileManager.default.fileExists(atPath: outURL.path) else {
            throw APIError.message("视频转码失败")
        }
        return outURL
    }

    /// 保存一组实况照片（静态图 + 配对视频）为真正的 Live Photo
    static func saveLivePhoto(image: URL, video: URL, creationDate: Date? = nil) async throws {
        let status = await PHPhotoLibrary.requestAuthorization(for: .addOnly)
        guard status == .authorized || status == .limited else {
            throw APIError.message("未获得相册写入权限，请在设置中允许访问相册")
        }
        do {
            try await PHPhotoLibrary.shared().performChanges {
                let request = PHAssetCreationRequest.forAsset()
                request.creationDate = creationDate ?? Date()
                request.addResource(with: .photo, fileURL: image, options: nil)
                let options = PHAssetResourceCreationOptions()
                options.shouldMoveFile = false
                request.addResource(with: .pairedVideo, fileURL: video, options: options)
            }
        } catch {
            throw APIError.message("保存实况失败：\(error.localizedDescription)")
        }
    }
}

// MARK: - 分享面板

struct ShareSheet: UIViewControllerRepresentable {
    let items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}

// MARK: - 剪贴板

enum Clipboard {
    static func copy(_ text: String) {
        UIPasteboard.general.string = text
    }

    static func read() -> String? {
        UIPasteboard.general.string
    }
}

