import SwiftUI
import WebKit

struct LocalPanel: View {
    @EnvironmentObject var store: AppStore
    @Environment(\.dismiss) var dismiss
    @State private var mode = 0
    @State private var manual = ""
    @State private var sites = ""
    @State private var chosen = ""
    @State private var note = ""
    @State private var confirmed = false
    @State private var task: Task<Void,Never>?
    @State private var preview: ParseResponse?
    @State private var original = ""
    @State private var refresh = 0
    var source: String { AppStore.extractURL(store.inputText) }
    var platform: LocalPlatform? { LocalPlatform.match(source) }
    var key: String { "local.forms." + (platform?.rawValue ?? "其他") }
    var routes: [URL] {
        var seen = Set<String>()
        return sites.split(whereSeparator: { $0.isWhitespace }).compactMap {
            guard let url = URL(string:String($0)), LocalForm.valid(url),
                  url.query == nil, url.fragment == nil, let h = url.host,
                  seen.insert(h).inserted else { return nil }
            return url
        }.prefix(3).map { $0 }
    }
    var body: some View {
        NavigationStack {
            Form {
                Section(platform?.rawValue ?? "抖音 · 小红书 · 快手 · X") {
                    TextField("分享链接或文案",text:$store.inputText,axis:.vertical)
                        .lineLimit(1...3)
                    Picker("方式",selection:$mode) {
                        Text("自动").tag(0)
                        Text("辅助").tag(1)
                        Text("手动").tag(2)
                    }.pickerStyle(.segmented)
                }.disabled(task != nil)
                if mode == 2 {
                    Section("粘贴 HTTPS 视频或图片直链，每行一条") {
                        TextField("支持 MP4、MOV、JPG、PNG、WebP",text:$manual,axis:.vertical).lineLimit(3...8)
                        Button("检查媒体") { start() }.disabled(task != nil || manual.isEmpty)
                    }
                } else {
                    if platform == .dy {
                        Section("已有线路 · 无需配置网页") {
                            Button(mode == 0 ? "抖音专线解析" : "抖音专线预览") { nativeDouyin() }
                                .disabled(task != nil)
                        }
                    }
                    Section("此平台的授权解析页") {
                        if platform != nil {
                            Button("恢复候选站点") { sites = suggested; confirmed = false }
                            Text("实验线路 · 网站可能无法返回直链。仅在已获网站授权时启用。快析密钥不会发送给网页。").font(.footnote)
                        }
                        if routes.isEmpty {
                            Text("请先输入支持的作品链接，或添加允许自动提交的页面。")
                                .font(.footnote).foregroundStyle(.secondary)
                        }
                        TextField("HTTPS 网页地址，每行一家，最多三家",text:$sites,axis:.vertical)
                            .lineLimit(2...5).onChange(of: sites) { confirmed = false; chosen = ""; preview = nil }
                        ForEach(routes,id:\.self) { site in
                            Button {
                                chosen = site.absoluteString
                                preview = nil
                            } label: {
                                HStack {
                                    if mode == 1 { Image(systemName: chosen == site.absoluteString ? "checkmark.circle.fill":"circle") }
                                    Text(site.host ?? "")
                                    Spacer()
                                    Text(stats(site)).font(.caption).foregroundStyle(.secondary)
                                }
                            }.disabled(mode == 0)
                        }
                        Text(mode == 0 ? "按顺序发送作品链接，失败时切换。遇到验证立即停止。" : "选中一家后提交，确认结果再导入。不会弹出原网页。")
                            .font(.footnote)
                        Toggle("我有权使用素材，且所选站点允许自动填表",isOn:$confirmed)
                        Button(mode == 0 ? "开始自动解析":"提交到所选站点") { start() }
                            .disabled(!confirmed || platform == nil || routes.isEmpty || (mode == 1 && chosen.isEmpty))
                    }.disabled(task != nil)
                }
                if task != nil { Button("停止",role:.destructive) { stop() } }
                if !note.isEmpty { Text(note) }
                if let response = preview, let data = response.data {
                    Section("确认结果") {
                        Text(data.title ?? "媒体")
                        Text("视频 \(max(data.videoBackup.count, data.primaryVideoUrl.isEmpty ? 0 : 1)) 条 · 图片 \(data.images.count) 张")
                        ForEach(hosts(data),id:\.self) { Text($0) }
                        Button("返回快析并导入") { store.acceptLocal(response,source:original); dismiss() }
                    }
                }
            }
            .textInputAutocapitalization(.never).autocorrectionDisabled()
            .navigationTitle("本地解析").navigationBarTitleDisplayMode(.inline)
            .toolbar { Button("关闭") { stop(); dismiss() } }
            .onAppear { restore() }
            .onChange(of: store.inputText) { preview = nil; note = "" }
            .onChange(of: key) { restore() }
            .onChange(of: mode) { preview = nil; note = ""; confirmed = false }
            .onChange(of: manual) { preview = nil; note = "" }
            .onDisappear { stop() }
        }
    }
    func hosts(_ data: ParseData) -> [String] {
        let all = data.images + [data.primaryVideoUrl] + data.videoBackup.compactMap { $0.url }
        return Set(all.compactMap { URL(string:$0)?.host }).sorted()
    }
    var suggested: String {
        switch platform {
        case .red: return "https://akvideo.cc/\nhttps://clickdown.net/"
        case .dy, .ks, .x: return "https://clickdown.net/\nhttps://akvideo.cc/"
        case nil: return ""
        }
    }
    func restore() {
        sites = UserDefaults.standard.string(forKey:key) ?? suggested
        confirmed = false
        chosen = ""
    }
    func stop() { task?.cancel(); task = nil; note = "" }
    func stats(_ site:URL) -> String {
        let _ = refresh
        let d = UserDefaults.standard, prefix = key + site.absoluteString
        return "识别 \(d.integer(forKey:prefix+"ok"))/\(d.integer(forKey:prefix+"total"))"
    }
    func record(_ site:URL,_ ok:Bool) {
        let d = UserDefaults.standard, prefix = key + site.absoluteString
        for suffix in ok ? ["ok","total"] : ["total"] {
            d.set(d.integer(forKey:prefix+suffix)+1,forKey:prefix+suffix)
        }
        refresh += 1
    }
    func nativeDouyin() {
        let link = source
        original = link
        preview = nil
        note = "正在请求抖音专线"
        task = Task { @MainActor in
            defer { if !Task.isCancelled { task = nil } }
            do {
                let result = try await Channels.parse(link)
                try Task.checkCancellation()
                if mode == 0 { store.acceptLocal(result,source:link); dismiss() }
                else { preview = result; note = "解析完成，请确认导入" }
            } catch {
                if !Task.isCancelled { note = error.localizedDescription }
            }
        }
    }
    func start() {
        note = ""; preview = nil
        let link = source
        original = link
        if mode == 2 {
            let rows = manual.split(whereSeparator: { $0.isWhitespace }).prefix(80).map { ["url":String($0)] }
            original = platform == nil ? (rows.first?["url"] ?? "") : link
            preview = convert(rows)
            if preview == nil { note = "未识别到支持的直链" }
            return
        }
        guard let u = URL(string:link), LocalForm.valid(u), platform != nil else { note = "请检查作品链接"; return }
        let queue = routes.filter { mode == 0 || $0.absoluteString == chosen }
        UserDefaults.standard.set(routes.map(\.absoluteString).joined(separator:"\n"),forKey:key)
        task = Task { @MainActor in
            defer { if !Task.isCancelled { task = nil } }
            for site in queue {
                guard !Task.isCancelled else { return }
                note = "正在解析 · " + (site.host ?? "")
                do {
                    let rows = try await LocalForm(site).run(link)
                    try Task.checkCancellation()
                    guard let response = convert(rows) else { throw LocalForm.Failure("未找到支持的 HTTPS 媒体") }
                    record(site,true)
                    if mode == 0 { store.acceptLocal(response,source:link); dismiss() }
                    else { preview = response; note = "解析完成，请核对媒体来源" }
                    return
                } catch {
                    if Task.isCancelled { return }
                    record(site,false)
                    note = error.localizedDescription
                    if note.contains("验证") { return }
                }
            }
        }
    }
    func convert(_ rows:[[String:String]]) -> ParseResponse? {
        var seen = Set<String>(), videos = [[String:String]](), images = [String]()
        var info = [String:String]()
        for row in rows {
            guard let s = row["url"], let u = URL(string:s), LocalForm.valid(u), seen.insert(s).inserted else { continue }
            let ext = u.pathExtension.lowercased()
            if ["jpg","jpeg","webp","png","heic"].contains(ext) || (ext.isEmpty && row["mediaType"] == "image") { images.append(s) }
            else if ["mp4","mov","m4v"].contains(ext) || (ext.isEmpty && row["mediaType"] == "video") {
                videos.append(["url":s,"label":row["quality"] ?? "视频 \(videos.count+1)"])
            } else { continue }
            if info.isEmpty { info = row }
        }
        guard !images.isEmpty || !videos.isEmpty else { return nil }
        var data: ParseObject = ["type": videos.isEmpty ? "image":"video","images":images,"video_backup":videos,
            "title":(info["title"] ?? "").isEmpty ? "本地解析" : (info["title"] ?? ""),"author":["name":info["author"] ?? ""]]
        data["url"] = videos.first?["url"]
        if let cover = info["cover"], let url = URL(string:cover), LocalForm.valid(url) { data["cover"] = cover }
        else { data["cover"] = images.first }
        return ParseResponse(json:["code":200,"platform":platform?.rawValue ?? "本地","data":data])
    }
}
