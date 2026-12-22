import SwiftUI

typealias ParseObject = [String: Any]

enum Channels {
    static let nodes = ["https://douyin-api-us.yokiasoft.com", "http://120.25.195.76:8008", "http://43.139.128.125:8008"]
    static func post(_ path: String, _ body: ParseObject, node: Int) async throws -> ParseObject {
        let index = nodes.indices.contains(node) ? node : 0
        var request = URLRequest(url: URL(string: nodes[index] + "/douyin/" + path + "/")!)
        request.httpMethod = "POST"
        request.timeoutInterval = 25
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONSerialization.data(withJSONObject: body)
        let (bytes, response) = try await URLSession.shared.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200,
              let json = try JSONSerialization.jsonObject(with: bytes) as? ParseObject else {
            throw APIError.message("节点无法连接，请切换线路")
        }
        guard json.intv("code") == 200, let data = json.dict("data") else {
            throw APIError.message(json.str("msg") ?? "节点未返回数据")
        }
        return data
    }

    static func resolve(_ link: String, node: Int) async throws -> ParseObject {
        guard let url = URL(string: link), let host = url.host?.lowercased(),
              host == "douyin.com" || host.hasSuffix(".douyin.com") else {
            throw APIError.message("此线路仅支持抖音链接")
        }
        let path = url.pathComponents
        if path.count >= 3 {
            if path[1] == "user" { return ["sec_uid": path[2]] }
            if ["note","video"].contains(path[1]) { return ["aweme_id": path[2]] }
        }
        return try await post("redirect", ["url": link], node: node)
    }

    static func detail(_ id: String, node: Int) async throws -> ParseObject {
        let result = try await post("video", ["aweme_id": id, "quality": true], node: node)
        guard let item = result.dict("aweme_detail") else { throw APIError.message("作品详情为空") }
        return item
    }

    static func parse(_ link: String, node: Int) async throws -> ParseResponse {
        let info = try await resolve(link, node: node)
        guard let id = info.str("aweme_id") else { throw APIError.message("作者主页请点「作品」打开") }
        let item = try await detail(id, node: node)
        let data = map(item)
        guard !data.extractAllImages().isEmpty || !data.primaryVideoUrl.isEmpty else {
            throw APIError.message("未找到可播放的媒体")
        }
        var result = ParseResponse(json: ["code": 200, "platform": "douyin"])
        result.data = data
        return result
    }

    static func map(_ item: ParseObject) -> ParseData {
        func link(_ value: ParseObject?) -> String {
            let links = value?.stringArray("url_list") ?? []
            return links.first { $0.hasPrefix("https://") } ?? links.first ?? ""
        }
        let author = item.dict("author") ?? [:]
        let video = item.dict("video") ?? [:]
        let music = item.dict("music") ?? [:]
        var images = [String]()
        var pairs = [[String:String]]()
        for picture in item.dictArray("images") {
            var photo = link(picture)
            if photo.isEmpty { photo = picture.stringArray("download_url_list").first ?? "" }
            guard !photo.isEmpty else { continue }
            images.append(photo)
            let motion = link(picture.dict("video")?.dict("play_addr"))
            if !motion.isEmpty { pairs.append(["image": photo, "video": motion]) }
        }
        let rates = video.dictArray("bit_rate").sorted { ($0.i64("bit_rate") ?? 0) > ($1.i64("bit_rate") ?? 0) }
        var backups = [ParseObject]()
        for rate in rates {
            let address = link(rate.dict("play_addr"))
            guard !address.isEmpty else { continue }
            var entry = rate
            entry["url"] = address
            entry["label"] = rate.str("gear_name") ?? "高清"
            backups.append(entry)
        }
        var data: ParseObject = ["images": images, "live_photo": pairs, "title": item.str("desc") ?? "抖音作品"]
        data["type"] = images.isEmpty ? "video" : (pairs.isEmpty ? "image" : "live")
        data["author"] = ["name": author.str("nickname") ?? "", "id": author.str("sec_uid") ?? "", "avatar": link(author.dict("avatar_thumb"))]
        data["music"] = ["title": music.str("title") ?? "", "author": music.str("author") ?? "", "url": link(music.dict("play_url")), "cover": link(music.dict("cover_hd") ?? music.dict("cover"))]
        data["extra"] = ["statistics": item.dict("statistics") ?? [:]]
        data["create_time"] = item["create_time"]
        data["cover"] = link(video.dict("cover") ?? item.dict("cover"))
        if images.isEmpty {
            data["video_backup"] = backups
            data["duration"] = (video.dbl("duration") ?? 0) / 1000
            let normal = link(video.dict("play_addr"))
            let best = backups.first?.str("url") ?? normal
            data["url"] = UserDefaults.standard.object(forKey: "prefer_high_quality") as? Bool == false && !normal.isEmpty ? normal : best
        }
        return ParseData(json: data)
    }
}

struct EngineBar: View {
    @AppStorage("engine") private var engine = 0
    @AppStorage("node") private var node = 0
    @State private var showing = false
    var body: some View {
        HStack {
            Menu {
                Picker("解析引擎", selection: $engine) {
                    Text("综合解析").tag(0)
                    Text("抖音原画").tag(1)
                    Text("抖音专线").tag(2)
                }
                Picker("专线及作者作品节点", selection: $node) {
                    Text("海外 · HTTPS").tag(0)
                    Text("国内主线 · HTTP").tag(1)
                    Text("国内备用 · HTTP").tag(2)
                }
            } label: {
                Label(engine == 2 ? "抖音专线" : engine == 1 ? "抖音原画" : "综合解析", systemImage: "slider.horizontal.3")
            }
            Spacer()
            Button("作品", systemImage: "person.crop.square.stack") { showing = true }
        }
        .buttonStyle(.glass)
        .sheet(isPresented: $showing) { AuthorBrowser() }
    }
}

struct SavedDownloads: View {
    @State private var urls = DownloadManager.savedFiles()
    @State private var error = ""
    var body: some View {
        List(urls, id: \.self) { url in
            ShareLink(item: url) {
                Label(url.lastPathComponent, systemImage: "square.and.arrow.up").lineLimit(2)
            }.swipeActions {
                Button("删除", role: .destructive) {
                    do { try FileManager.default.removeItem(at: url); urls.removeAll { $0 == url } }
                    catch { self.error = error.localizedDescription }
                }
            }
        }
        .overlay { if urls.isEmpty { ContentUnavailableView("暂无下载", systemImage: "arrow.down.circle") } }
        .navigationTitle("下载管理")
        .alert("删除失败", isPresented: Binding(get: { !error.isEmpty }, set: { _ in error = "" })) { Button("好") {} } message: { Text(error) }
    }
}

private struct AuthorPost: Identifiable {
    let id: String
    let data: ParseData
    var links: [String] {
        let images = data.extractAllImages()
        return images.isEmpty ? [data.primaryVideoUrl].filter { !$0.isEmpty } : images
    }
}

private struct AuthorBrowser: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss
    @AppStorage("node") private var node = 0
    @State private var input = ""
    @State private var posts = [AuthorPost]()
    @State private var selection = Set<String>()
    @State private var cursor: Int64 = 0
    @State private var author = ""
    @State private var busy = false
    @State private var more = false
    @State private var message = ""
    @State private var filter = 0
    @State private var confirm = false
    private var visible: [AuthorPost] {
        posts.filter { filter == 0 || $0.data.isImagePost == (filter == 2) }
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    TextField("抖音主页或作品链接", text: $input).textInputAutocapitalization(.never)
                    Button("查询作品") { load(reset: true) }.disabled(busy || input.isEmpty)
                }
                if !message.isEmpty { Text(message).foregroundStyle(.secondary) }
                Picker("类型", selection: $filter) {
                    Text("全部").tag(0)
                    Text("视频").tag(1)
                    Text("图集").tag(2)
                }.pickerStyle(.segmented)
                ForEach(visible) { post in
                    HStack {
                        Button {
                            if !selection.insert(post.id).inserted { selection.remove(post.id) }
                        } label: {
                            Image(systemName: selection.contains(post.id) ? "checkmark.circle.fill" : "circle")
                        }.disabled(post.links.isEmpty)
                        RemoteImage(url: post.data.cover ?? post.links.first ?? "")
                            .frame(width: 50, height: 64).clipShape(.rect(cornerRadius: 10))
                        Button(post.data.title ?? "查看作品") {
                            let url = "https://www.douyin.com/video/" + post.id
                            store.selectedTab = 0
                            store.setInput(url)
                            dismiss()
                            store.parse(url, engineOverride: 2)
                        }.lineLimit(3)
                    }.buttonStyle(.borderless)
                }
                if busy { ProgressView() }
                else if more { Button("加载更多") { load(reset: false) } }
            }
            .navigationTitle("作者作品")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("关闭") { dismiss() } }
                ToolbarItemGroup(placement: .bottomBar) {
                    Button("全选") { selection = Set(visible.filter { !$0.links.isEmpty }.map(\.id)) }
                    Button("取消选择") { selection.removeAll() }
                    Spacer()
                    Button("下载 (\(selection.count))") { confirm = true }.disabled(selection.isEmpty)
                }
            }
            .confirmationDialog("批量下载所选作品？", isPresented: $confirm, titleVisibility: .visible) {
                Button("下载到文件") {
                    let links = posts.filter { selection.contains($0.id) }.flatMap(\.links)
                    let photos = Set(posts.filter { $0.data.isImagePost }.flatMap(\.links))
                    dismiss()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                        DownloadManager.shared.downloadBatch(urls: links, baseTitle: "作者作品", ext: "mp4", title: "批量下载", photos: photos)
                    }
                }
            }
        }.onAppear { input = store.inputText }
    }

    private func load(reset: Bool) {
        busy = true
        message = ""
        let url = AppStore.extractURL(input)
        if reset {
            cursor = 0
            posts.removeAll()
            selection.removeAll()
            more = false
            author = ""
        }
        Task {
            defer { busy = false }
            do {
                if reset {
                    let record = try await Channels.resolve(url, node: node)
                    var uid = record.str("sec_uid")
                    if uid == nil, let id = record.str("aweme_id") {
                        let detail = try await Channels.detail(id, node: node)
                        uid = detail.dict("author")?.str("sec_uid")
                    }
                    guard let uid else { throw APIError.message("无法识别作者，请粘贴抖音主页链接") }
                    author = uid
                }
                let page = try await Channels.post("user/post", ["sec_id": author, "max_cursor": cursor, "min_cursor": 0, "count": 20], node: node)
                for row in page.dictArray("aweme_list") {
                    let item = row.dict("aweme_detail") ?? row
                    guard let id = item.str("aweme_id"), !posts.contains(where: { $0.id == id }) else { continue }
                    posts.append(AuthorPost(id: id, data: Channels.map(item)))
                }
                let next = page.i64("max_cursor") ?? 0
                more = page.bool("has_more") == true && next != cursor
                cursor = next
                if posts.isEmpty { message = "暂无公开作品" }
            } catch { message = error.localizedDescription }
        }
    }
}

struct NodeSettings: View {
    @AppStorage("node") private var selected = 0
    @AppStorage("chooseFastest") private var automatic = false
    @State private var timings = [Int:Int]()
    @State private var testing = false
    let names = ["海外 · HTTPS", "国内主线 · HTTP", "国内备用 · HTTP"]

    var body: some View {
        List {
            Section {
                ForEach(names.indices, id: \.self) { index in
                    Button {
                        automatic = false
                        selected = index
                    } label: {
                        HStack {
                            Text(names[index])
                            Spacer()
                            if let ms = timings[index] {
                                Text(ms < 0 ? "超时" : "\(ms) ms").foregroundStyle(.secondary)
                            }
                            if index == selected { Image(systemName: "checkmark") }
                        }
                    }
                }
            } footer: {
                Text("仅用于抖音专线和作者作品。HTTP 线路会明文传输链接及作品信息。测速仅访问节点根地址，不发送密钥或作品链接。")
            }
            Toggle("测速后自动选最快线路（含 HTTP）", isOn: $automatic)
            Button(testing ? "正在测速…" : "测试全部节点") {
                testing = true
                timings = [:]
                Task {
                    await withTaskGroup(of: (Int, Int).self) { group in
                        for (index, base) in Channels.nodes.enumerated() {
                            group.addTask {
                                var request = URLRequest(url: URL(string: base)!, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 6)
                                request.httpMethod = "HEAD"
                                let start = Date()
                                do {
                                    _ = try await URLSession.shared.data(for: request)
                                    return (index, Int(Date().timeIntervalSince(start) * 1000))
                                } catch { return (index, -1) }
                            }
                        }
                        for await (index, ms) in group { timings[index] = ms }
                    }
                    if automatic, let best = timings.filter({ $0.value >= 0 }).min(by: { $0.value < $1.value }) {
                        selected = best.key
                    }
                    testing = false
                }
            }.disabled(testing)
        }.navigationTitle("专线测速")
    }
}
