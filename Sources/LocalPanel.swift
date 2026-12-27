import SwiftUI
import WebKit

struct LocalPanel: View {
    @EnvironmentObject var store: AppStore
    @Environment(\.dismiss) var dismiss
    @State private var mode = 0
    @State private var manual = ""
    @State private var chosen: WebRoute?
    @State private var note = ""
    @State private var confirmed = false
    @State private var task: Task<Void,Never>?
    @State private var preview: ParseResponse?
    @State private var original = ""
    @State private var refresh = 0
    var source: String { AppStore.extractURL(store.inputText) }
    var platform: LocalPlatform? { LocalPlatform.match(source) }
    var key: String { "local.forms." + (platform?.rawValue ?? "其他") }
    var routes: [WebRoute] { WebRoute.preferred(platform) }
    var body: some View {
        NavigationStack {
            Form {
                Section(platform?.rawValue ?? "抖音 · 小红书 · 快手 · X") {
                    TextField("分享链接或文案",text:$store.inputText,axis:.vertical)
                        .lineLimit(1...3).accessibilityIdentifier("source-field")
                    Picker("方式",selection:$mode) {
                        Text("自动").tag(0)
                        Text("辅助").tag(1)
                        Text("手动").tag(2)
                    }.pickerStyle(.segmented)
                }.disabled(task != nil)
                if let route = OpenMedia.route(source), mode != 2 {
                    Section("综合解析失败后自动切换") {
                        let d = UserDefaults.standard
                        LabeledContent("公开接口 · 识别次数", value: "\(d.integer(forKey:route.prefix+".ok"))/\(d.integer(forKey:route.prefix+".total"))")
                        Button("使用综合解析") { dismiss(); store.parse(source) }.disabled(task != nil)
                    }
                }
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
                    Section("备用线路") {
                        if routes.isEmpty {
                            Text("请先粘贴抖音、小红书、快手或 X 的作品链接。").foregroundStyle(.secondary)
                        }
                        ForEach(routes,id:\.self) { route in
                            Button {
                                chosen = route
                                preview = nil
                            } label: {
                                HStack {
                                    if mode == 1 {
                                        Image(systemName: chosen == route ? "checkmark.circle.fill":"circle")
                                    }
                                    Text(route.label)
                                    Spacer()
                                    Text(stats(route)).font(.caption).foregroundStyle(.secondary)
                                }
                            }.buttonStyle(.plain).disabled(mode == 0)
                        }
                        Text(mode == 0 ? "作品链接将逐条发送给第三方解析服务。首条成功后停止，遇到验证也会停止。" : "只将作品链接发送给选定的第三方服务，确认结果后再导入。")
                            .font(.footnote).foregroundStyle(.secondary)
                        Toggle("我有权处理此内容，并已获服务方自动解析许可",isOn:$confirmed)
                        Button(mode == 0 ? "开始自动解析":"预览解析结果") { start() }
                            .disabled(!confirmed || routes.isEmpty || (mode == 1 && chosen == nil))
                    }.disabled(task != nil)
                }
                if task != nil {
                    HStack { ProgressView(); Spacer(); Button("停止",role:.destructive) { stop() } }
                }
                if !note.isEmpty { Text(note) }
                if let response = preview, let data = response.data {
                    Section("确认结果") {
                        Text(WebRoute.clean(data.title).isEmpty ? "媒体" : WebRoute.clean(data.title))
                        Text("视频 \(max(data.videoBackup.count, data.primaryVideoUrl.isEmpty ? 0 : 1)) 条 · 图片 \(data.images.count) 张")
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
    func restore() {
        confirmed = false
        chosen = routes.first
    }
    func stop() { task?.cancel(); task = nil; note = "" }
    func stats(_ site:WebRoute) -> String {
        let _ = refresh
        let d = UserDefaults.standard, prefix = key + "." + site.rawValue
        return "识别 \(d.integer(forKey:prefix+"ok"))/\(d.integer(forKey:prefix+"total"))"
    }
    func record(_ site:WebRoute,_ ok:Bool) {
        let d = UserDefaults.standard, prefix = key + "." + site.rawValue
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
                if !Task.isCancelled { note = "专线暂时无法解析，请稍后重试" }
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
        let queue = routes.filter { mode == 0 || $0 == chosen }
        task = Task { @MainActor in
            defer { if !Task.isCancelled { task = nil } }
            for site in queue {
                guard !Task.isCancelled else { return }
                note = "正在解析 · " + (site.label)
                do {
                    let rows = try await LocalForm(site.address).run(link)
                    try Task.checkCancellation()
                    guard let response = convert(rows) else { throw LocalForm.Failure("未找到支持的 HTTPS 媒体") }
                    record(site,true)
                    if mode == 0 { store.acceptLocal(response,source:link); dismiss() }
                    else { preview = response; note = "解析完成，请确认导入" }
                    return
                } catch {
                    if Task.isCancelled { return }
                    record(site,false)
                    note = (error as? LocalForm.Failure)?.message ?? "解析暂时不可用"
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
                videos.append(["url":s,"label":WebRoute.clean(row["quality"]).isEmpty ? "视频 \(videos.count+1)" : WebRoute.clean(row["quality"])])
            } else { continue }
            if info.isEmpty { info = row.mapValues { WebRoute.clean($0) }; info["cover"] = row["cover"] }
        }
        guard !images.isEmpty || !videos.isEmpty else { return nil }
        var data: ParseObject = ["type": videos.isEmpty ? "image":"video","images":images,"video_backup":videos,
            "title":(info["title"] ?? "").isEmpty ? "本地解析" : (info["title"] ?? ""),"author":["name":info["author"] ?? ""]]
        data["url"] = videos.first?["url"]
        if let cover = info["cover"], let url = URL(string:cover), LocalForm.valid(url) { data["cover"] = cover }
        else { data["cover"] = images.first }
        return ParseResponse(json:["code":200,"platform":SupportedPlatforms.detect(original),"data":data])
    }
}
