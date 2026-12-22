import UIKit
import UniformTypeIdentifiers
import SwiftUI

final class ShareController: UIViewController {
    override func viewDidLoad() {
        super.viewDidLoad()
        let providers = (extensionContext?.inputItems as? [NSExtensionItem] ?? []).flatMap { $0.attachments ?? [] }
        let host = UIHostingController(rootView: SharedLink(providers: providers) { [weak self] in
            self?.extensionContext?.completeRequest(returningItems: nil)
        })
        addChild(host)
        host.view.frame = view.bounds
        host.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(host.view)
        host.didMove(toParent: self)
    }
}

private struct SharedLink: View {
    let providers: [NSItemProvider]
    let close: () -> Void
    @State private var text = ""
    @State private var status = "正在读取分享内容…"
    @State private var results: [URL] = []
    @State private var busy = false
    var body: some View {
        NavigationStack {
            List {
                TextField("分享链接", text: $text, axis: .vertical)
                Text(status).foregroundStyle(.secondary)
                Button("解析", systemImage: "link") { Task { await parse() } }
                    .buttonStyle(.glassProminent).disabled(busy || text.isEmpty)
                ForEach(results.indices, id: \.self) { i in
                    HStack {
                        Link("查看媒体 \(i + 1)", destination: results[i])
                        Spacer()
                        Button("复制") { UIPasteboard.general.string = results[i].absoluteString; status = "已复制直链" }
                    }.buttonStyle(.borderless)
                }
            }.navigationTitle("快析").toolbar { Button("完成", action: close) }
        }.task {
            for type in [UTType.url.identifier, UTType.plainText.identifier] {
                for provider in providers where provider.hasItemConformingToTypeIdentifier(type) {
                    let item = try? await provider.loadItem(forTypeIdentifier: type, options: nil)
                    let raw = (item as? URL)?.absoluteString ?? (item as? String) ?? ""
                    if let link = findLink(raw) { text = link; status = "确认后将链接发送至综合解析接口"; return }
                }
            }
            status = "未找到链接，请手动粘贴"
        }
    }
    func findLink(_ raw: String) -> String? {
        guard let detector = try? NSDataDetector(types: NSTextCheckingResult.CheckingType.link.rawValue),
              let url = detector.firstMatch(in: raw, range: NSRange(raw.startIndex..., in: raw))?.url,
              ["http","https"].contains(url.scheme ?? "") else { return nil }
        return url.absoluteString
    }
    func parse() async {
        guard let link = findLink(text) else { status = "请输入有效链接"; return }
        busy = true
        results = []
        status = "解析中…"
        defer { busy = false }
        var components = URLComponents(string: "https://api-new.ifphp.com/api/svparse")!
        components.queryItems = [URLQueryItem(name: "url", value: link)]
        guard let url = components.url else { status = "链接格式错误"; return }
        var request = URLRequest(url: url)
        request.setValue(Bundle.main.object(forInfoDictionaryKey: "VideoParseAPIKey") as? String, forHTTPHeaderField: "X-API-Key")
        do {
            let (bytes, _) = try await URLSession.shared.data(for: request)
            let json = try JSONSerialization.jsonObject(with: bytes) as? [String:Any]
            let data = json?["data"] as? [String:Any] ?? [:]
            var candidates = [data["url"] as? String]
            for field in ["images", "pics", "photos", "urls", "live_photo", "video_backup"] {
                for value in data[field] as? [Any] ?? [] {
                    let pair = value as? [String:Any]
                    candidates.append((value as? String) ?? (pair?["image"] as? String) ?? (pair?["url"] as? String))
                    candidates.append(pair?["video"] as? String)
                }
            }
            candidates.append((data["music"] as? [String:Any])?["url"] as? String)
            for case let candidate? in candidates {
                if let media = URL(string: candidate), ["https","http"].contains(media.scheme ?? ""), !results.contains(media) { results.append(media) }
            }
            status = results.isEmpty ? (json?["msg"] as? String ?? "未找到媒体") : (data["title"] as? String ?? "解析完成")
        } catch { status = error.localizedDescription }
    }
}
