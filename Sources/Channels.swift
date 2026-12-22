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
        var parsed = ParseData(json: data)
        parsed.creator = Creator(id: author.str("sec_uid") ?? "", name: parsed.author?.name ?? "作者", avatar: parsed.author?.avatar ?? "", bio: author.str("signature") ?? "", fans: author.i64("follower_count"), likes: author.i64("total_favorited"))
        return parsed
    }
}

struct EngineBar: View {
    @AppStorage("engine") private var engine = 0
    @AppStorage("node") private var node = 0
    @State private var showing = false
    var body: some View {
        HStack {
            Button("作者作品", systemImage: "person.crop.square.stack") { showing = true }
            Spacer()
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

        }
        .buttonStyle(.glass)
        .sheet(isPresented: $showing) { NavigationStack { AuthorBrowser() } }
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

struct Creator: Identifiable, Codable {
    var id: String
    var name: String
    var avatar: String
    var bio: String
    var fans: Int64?
    var likes: Int64?
    var home: String { "https://www.douyin.com/user/" + id }
    static func saved(_ data: Data) -> [Creator] {
        (try? JSONDecoder().decode([Creator].self, from: data)) ?? []
    }
}

struct FavoriteAuthors: View {
    @AppStorage("creators") var raw = Data()
    var body: some View {
        List {
            ForEach(Creator.saved(raw)) { creator in
                NavigationLink {
                    AuthorBrowser(seed: creator, source: creator.home)
                } label: {
                    HStack {
                        RemoteImage(url: creator.avatar).frame(width: 46, height: 46).clipShape(Circle())
                        Text(creator.name)
                    }
                }
            }.onDelete { indices in
                var all = Creator.saved(raw)
                all.remove(atOffsets: indices)
                raw = (try? JSONEncoder().encode(all)) ?? Data()
            }
        }.navigationTitle("收藏作者")
        .overlay { if Creator.saved(raw).isEmpty { ContentUnavailableView("暂无收藏作者", systemImage: "person.crop.circle.badge.plus", description: Text("点击解析结果中的作者头像，再点星标收藏。")) } }
    }
}

struct AuthorBrowser: View {
    var seed: Creator? = nil
    var source = ""
    @AppStorage("creators") private var raw = Data()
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
    @State private var selecting = false
    @State private var profile: Creator?
    @State private var started = false
    private var visible: [AuthorPost] {
        posts.filter { filter == 0 || $0.data.isImagePost == (filter == 2) }
    }
    private var starred: Bool { Creator.saved(raw).contains { $0.id == author } }
    private func toggle(_ post: AuthorPost) {
        guard !post.links.isEmpty else { return }
        if !selection.insert(post.id).inserted { selection.remove(post.id) }
    }
    private func open(_ post: AuthorPost) {
        if selecting { toggle(post); return }
        let url = "https://www.douyin.com/video/" + post.id
        dismiss()
        store.parseRootID = UUID()
        store.selectedTab = 0
        store.setInput(url)
        store.parse(url, engineOverride: 2)
    }
    @ViewBuilder private var heading: some View {
        if let person = profile {
            VStack(spacing: 10) {
                RemoteImage(url: person.avatar).frame(width: 92, height: 92).clipShape(Circle())
                Text(person.name).font(.title.bold())
                if !person.bio.isEmpty { Text(person.bio).font(.subheadline).lineLimit(4) }
                HStack {
                    if let fans = person.fans { Text("粉丝 " + Fmt.count(fans)) }
                    if let likes = person.likes { Text("获赞 " + Fmt.count(likes)) }
                }.font(.caption.bold())
                if !author.isEmpty {
                    HStack {
                        Button(starred ? "已收藏" : "收藏", systemImage: starred ? "star.fill" : "star") {
                            var all = Creator.saved(raw).filter { $0.id != author }
                            if !starred { all.insert(person, at: 0) }
                            raw = (try? JSONEncoder().encode(all)) ?? raw
                        }
                        if let url = URL(string: person.home) { Link("原主页", destination: url) }
                        Button("复制", systemImage: "doc.on.doc") { Clipboard.copy(person.home); store.showToast("已复制主页") }.labelStyle(.iconOnly)
                    }.buttonStyle(.glass)
                }
            }.frame(maxWidth: .infinity).padding(.vertical, 18)
            .background { CoverGlow(link: person.avatar) }
        }
    }
    private func tile(_ post: AuthorPost) -> some View {
        Color.gray.opacity(0.12)
            .aspectRatio(post.data.isImagePost ? 0.85 : 0.68, contentMode: .fit)
            .overlay { RemoteImage(url: post.data.cover ?? post.data.images.first ?? "") }
            .overlay(alignment: .bottom) {
                HStack(spacing: 3) {
                    Image(systemName: post.data.isImagePost ? "square.stack.fill" : "play.fill")
                    Text(post.data.isImagePost ? "\(post.links.count)" : Fmt.duration(post.data.duration))
                    Spacer(minLength: 0)
                    if let n = post.data.statistics?.likeTotal { Text("♥ " + Fmt.count(n)) }
                }.font(.caption2.bold()).foregroundStyle(.white).padding(6).background(.black.opacity(0.46))
            }.overlay(alignment: .topTrailing) {
                if selecting { Image(systemName: selection.contains(post.id) ? "checkmark.circle.fill" : "circle").foregroundStyle(.white, .blue).padding(6) }
            }
            .clipShape(.rect(cornerRadius: 12)).contentShape(Rectangle())
            .onTapGesture { open(post) }
            .onLongPressGesture { selecting = true; toggle(post) }
            .accessibilityLabel(post.data.title ?? "作品")
    }
    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                if source.isEmpty {
                    HStack {
                        TextField("抖音主页或作品链接", text: $input).textInputAutocapitalization(.never)
                        Button("查询") { load(reset: true) }.disabled(busy || input.isEmpty)
                    }.padding().glassEffect()
                }
                heading
                Picker("类型", selection: $filter) {
                    Text("全部").tag(0)
                    Text("视频").tag(1)
                    Text("图集").tag(2)
                }.pickerStyle(.segmented)
                HStack(alignment: .top, spacing: 5) {
                    ForEach(0..<3, id: \.self) { column in
                        LazyVStack(spacing: 5) {
                            ForEach(Array(visible.enumerated()).filter { $0.offset % 3 == column }, id: \.element.id) { entry in tile(entry.element) }
                        }.frame(maxWidth: .infinity)
                    }
                }
                if busy { ProgressView() }
                else if !message.isEmpty {
                    Text(message).foregroundStyle(.secondary)
                    Button("重试") { load(reset: posts.isEmpty) }
                } else if more {
                    Button("加载更多") { load(reset: false) }.onAppear { load(reset: false) }
                }
            }.padding(.horizontal, 12)
        }
        .navigationTitle("作者作品").navigationBarTitleDisplayMode(.inline)
        .toolbar {
            Button(selecting ? "取消" : "选择") { selecting.toggle(); selection.removeAll() }
        }
        .safeAreaInset(edge: .bottom) {
            if selecting {
                HStack {
                    Button("全选当前分类") { selection = Set(visible.filter { !$0.links.isEmpty }.map(\.id)) }
                    Spacer()
                    Button("下载 (\(selection.count))") { confirm = true }.disabled(selection.isEmpty)
                }.padding().glassEffect().padding(.horizontal)
            }
        }
        .confirmationDialog("批量下载所选作品？", isPresented: $confirm, titleVisibility: .visible) {
            Button("下载到文件") {
                let chosen = posts.filter { selection.contains($0.id) }
                let photos = Set(chosen.filter { $0.data.isImagePost }.flatMap(\.links))
                DownloadManager.shared.downloadBatch(urls: chosen.flatMap(\.links), baseTitle: "作者作品", ext: "mp4", title: "批量下载", photos: photos)
                selection.removeAll()
                selecting = false
            }
        }
        .onAppear {
            guard !started else { return }
            started = true
            input = source.isEmpty ? store.inputText : source
            profile = seed
            if !source.isEmpty || seed != nil { load(reset: true) }
        }
    }
    private func load(reset: Bool) {
        guard !busy else { return }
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
                    let record: ParseObject
                    if let seed, !seed.id.isEmpty { record = ["sec_uid": seed.id] }
                    else { record = try await Channels.resolve(url, node: node) }
                    var uid = record.str("sec_uid")
                    if uid == nil, let id = record.str("aweme_id") {
                        let detail = try await Channels.detail(id, node: node)
                        uid = detail.dict("author")?.str("sec_uid")
                    }
                    guard let uid else { throw APIError.message("无法识别作者，请粘贴抖音主页链接") }
                    author = uid
                    profile = seed
                    profile?.id = uid
                }
                let page = try await Channels.post("user/post", ["sec_id": author, "max_cursor": cursor, "min_cursor": 0, "count": 20], node: node)
                for row in page.dictArray("aweme_list") {
                    let item = row.dict("aweme_detail") ?? row
                    guard let id = item.str("aweme_id"), !posts.contains(where: { $0.id == id }) else { continue }
                    let mapped = Channels.map(item)
                    if posts.isEmpty, let person = mapped.creator {
                        var nextPerson = person
                        nextPerson.id = author
                        nextPerson.fans = person.fans ?? seed?.fans
                        nextPerson.likes = person.likes ?? seed?.likes
                        if nextPerson.bio.isEmpty { nextPerson.bio = seed?.bio ?? "" }
                        profile = nextPerson
                    }
                    posts.append(AuthorPost(id: id, data: mapped))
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
