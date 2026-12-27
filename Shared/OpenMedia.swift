import Foundation

// Dedicated non-credentialed requests. Provider hosts never appear in user-facing errors.
enum OpenMedia: Equatable {
    typealias Object = [String: Any]
    case post(String)
    case note(String)

    static func route(_ link: String) -> Self? {
        guard let u = URL(string: link), ["https","http"].contains(u.scheme ?? ""),
              u.user == nil, u.password == nil, u.port == nil || u.port == 443,
              let host = u.host?.lowercased() else { return nil }
        func matches(_ domains: [String]) -> Bool {
            domains.contains { host == $0 || host.hasSuffix("." + $0) }
        }
        if matches(["x.com","twitter.com"]) {
            let parts = u.path.split(separator: "/")
            guard let i = parts.firstIndex(of: "status"), i > 0, i+1 < parts.count else { return nil }
            let id = String(parts[i+1])
            guard id.range(of: "^[0-9]{1,20}$",options:.regularExpression) != nil else { return nil }
            return .post(id)
        }
        if matches(["xhslink.com","xhslink.cn","xiaohongshu.com","rednote.com"]),
           !u.path.isEmpty, u.path != "/", var c = URLComponents(url:u,resolvingAgainstBaseURL:false) {
            c.scheme = "https"
            c.fragment = nil
            let items = c.queryItems?.filter { ["xsec_token","xsec_source","note_id","source"].contains($0.name) } ?? []
            c.queryItems = items.isEmpty ? nil : items
            if let source = c.string { return .note(source) }
        }
        return nil
    }

    var endpoint: URL {
        switch self {
        case .post(let id): return URL(string:"https://api.fxtwitter.com/2/status/"+id)!
        case .note(let link):
            var c=URLComponents(string:"https://api.odysphere.tech/jiexi/xhs")!
            c.queryItems = [URLQueryItem(name:"url",value:link)]
            c.percentEncodedQuery = c.percentEncodedQuery?.replacingOccurrences(of:"+", with:"%2B")
            return c.url!
        }
    }

    var prefix: String {
        switch self { case .post: return "fallback.x"; case .note: return "fallback.red" }
    }
    private func media(_ raw: Any?) -> String? {
        guard let s = raw as? String, var c = URLComponents(string:s), let host = c.host?.lowercased(),
              ["http","https"].contains(c.scheme ?? ""), c.port == nil || c.port == 443,
              c.user == nil, c.password == nil, !c.path.isEmpty else { return nil }
        let roots: [String]
        switch self {
        case .post: roots = ["twimg.com"]
        case .note: roots = ["xhscdn.com","xiaohongshu.com"]
        }
        guard roots.contains(where: { host == $0 || host.hasSuffix("." + $0) }) else { return nil }
        c.scheme = "https"
        return c.string
    }
    static func display(_ raw: String?, fallback: String) -> String {
        guard let raw, !raw.isEmpty, !["://","ifphp.com","bugpk","yokiasoft","fxtwitter","odysphere","akvideo","clickdown","x-api-key","key="].contains(where: { raw.localizedCaseInsensitiveContains($0) }) else { return fallback }
        return raw
    }
    private func text(_ raw: Any?) -> String {
        guard let s = raw as? String, !["fxtwitter.com","odysphere.tech","clickdown.net","akvideo.cc"].contains(where:{ s.localizedCaseInsensitiveContains($0) }) else { return "" }
        return s
    }
    func normalize(_ json: Object) -> Object? {
        guard json["code"] as? Int == 200 else { return nil }
        var data = Object(), images = [String](), videos = [Object](), live = [Object]()
        var cover: String?
        var platform = ""
        func append(_ raw: Any?, _ label: String) {
            guard let url = media(raw), !videos.contains(where: { $0["url"] as? String == url }) else { return }
            videos.append(["url":url, "label":label, "quality":label])
        }
        switch self {
        case .post(let id):
            guard let post = json["status"] as? Object, post["id"] as? String == id,
                  let meta = post["media"] as? Object else { return nil }
            platform = "twitter"
            let author=post["author"] as? Object ?? [:]
            guard author["protected"] as? Bool != true else { return nil }
            data["author"] = ["name":text(author["name"]),"avatar":media(author["avatar_url"]) ?? "","id":text(author["id"])]
            data["title"] = text(post["text"])
            data["desc"] = data["title"]
            images = (meta["photos"] as? [Object] ?? []).compactMap { media($0["url"]) }
            let clips = meta["videos"] as? [Object] ?? []
            for (index,v) in clips.prefix(8).enumerated() {
                let formats = (v["formats"] as? [Object] ?? []).filter { $0["container"] as? String == "mp4" }
                    .sorted { ($0["bitrate"] as? Int ?? 0) > ($1["bitrate"] as? Int ?? 0) }
                if index == 0 { cover = media(v["thumbnail_url"]); data["duration"] = v["duration"] }
                let label = clips.count > 1 ? "视频 \(index + 1) · " : ""
                for f in formats {
                    let rate = (f["bitrate"] as? Int ?? 0) / 1000
                    append(f["url"],label + (rate > 0 ? "\(rate) kbps" : "MP4"))
                }
                if let url=media(v["url"]), URL(string:url)?.pathExtension.lowercased() == "mp4" { append(url,label + "原画") }
            }
        case .note:
            guard let note = json["data"] as? Object else { return nil }
            platform = "xiaohongshu"
            let author = note["author"] as? Object ?? [:]
            data["author"] = ["name":text(author["name"]),"avatar":media(author["avatar"]) ?? "","id":text(author["id"])]
            let desc=text(note["desc"]), title=text(note["title"])
            data["title"] = title.isEmpty ? String(desc.prefix(100)) : title
            data["desc"] = desc
            cover=media(note["cover"])
            append(note["url"],"原画")
            append(note["video_backup"],"备用")
            for v in note["video_backup"] as? [Object] ?? [] { append(v["url"],text(v["label"])) }
            if videos.isEmpty {
                images=(note["images"] as? [String] ?? []).compactMap { media($0) }
                for pair in note["live_photo"] as? [Object] ?? [] {
                    if let i=media(pair["image"]),let v=media(pair["video"]) {
                        if !images.contains(i) { images.append(i) }
                        live.append(["image":i,"video":v])
                    }
                }
            }
        }
        guard !videos.isEmpty || !images.isEmpty else { return nil }
        data["type"] = !videos.isEmpty ? "video" : (live.isEmpty ? "image" : "live")
        data["cover"] = cover ?? images.first
        data["url"] = videos.first?["url"]
        data["quality"] = videos.first?["label"]
        data["images"] = images
        data["live_photo"] = live
        data["video_backup"] = videos
        return ["code":200,"platform":platform,"data":data]
    }

    // Some public note videos return an empty body to a plain GET. Request the complete file.
    static func prepareDownload(_ request: inout URLRequest) {
        guard let u = request.url, u.scheme == "https", u.host?.lowercased().hasSuffix(".xhscdn.com") == true,
              u.pathExtension.lowercased() == "mp4", request.value(forHTTPHeaderField:"Range") == nil else { return }
        request.setValue("bytes=0-",forHTTPHeaderField:"Range")
    }

    static func completeDownload(_ response: HTTPURLResponse, bytes: Int64) -> Bool {
        guard bytes > 0, (200..<300).contains(response.statusCode), response.mimeType != "text/html" else { return false }
        guard response.url?.host?.lowercased().hasSuffix(".xhscdn.com") == true else { return true }
        if response.statusCode == 206 {
            guard let range = response.value(forHTTPHeaderField:"Content-Range"),
                  let total = range.split(separator:"/").last.flatMap({ Int64($0) }) else { return false }
            return bytes == total
        }
        return response.expectedContentLength < 0 || bytes == response.expectedContentLength
    }

    static func usable(_ response: Object) -> Bool {
        guard String(describing:response["code"] ?? "") == "200",
              let data=response["data"] as? Object else { return false }
        func valid(_ x: Any?) -> Bool {
            guard let s=x as? String, let u=URL(string:s), u.host != nil else { return false }
            return u.scheme == "https" || u.scheme == "http"
        }
        if valid(data["url"]) { return true }
        for field in ["images","pics","urls","photos","image_list","img_list","live_photo","video_backup"] {
            if (data[field] as? [Any] ?? []).contains(where: {
                let v = $0 as? Object
                return valid($0) || valid(v?["url"]) || valid(v?["image"]) || valid(v?["video"])
            }) { return true }
        }
        return false
    }

    func fetch() async throws -> Object {
        let d=UserDefaults.standard
        guard d.double(forKey:prefix+".retry") < Date().timeIntervalSince1970 else { throw Failure() }
        d.set(d.integer(forKey:prefix+".total")+1,forKey:prefix+".total")
        var req=URLRequest(url:endpoint,cachePolicy:.reloadIgnoringLocalCacheData,timeoutInterval:18)
        req.setValue("application/json", forHTTPHeaderField:"Accept")
        let session=URLSession(configuration:.ephemeral, delegate:NoRedirect(),delegateQueue:nil)
        defer { session.finishTasksAndInvalidate() }
        do {
            let (bytes,response)=try await session.data(for:req)
            try Task.checkCancellation()
            guard let res=response as? HTTPURLResponse else { throw Failure() }
            if res.statusCode == 429 {
                let wait = Double(res.value(forHTTPHeaderField:"Retry-After") ?? "") ?? 60
                d.set(Date().timeIntervalSince1970+max(60,wait),forKey:prefix+".retry")
            }
            guard res.statusCode == 200, bytes.count <= 4_000_000,
                  let obj = try JSONSerialization.jsonObject(with:bytes) as? Object,
                  let result=normalize(obj) else { throw Failure() }
            d.set(d.integer(forKey:prefix+".ok")+1,forKey:prefix+".ok")
            d.set(0,forKey:prefix+".failures")
            return result
        } catch {
            try Task.checkCancellation()
            let n=d.integer(forKey:prefix+".failures")+1
            d.set(n,forKey:prefix+".failures")
            if n >= 3 {
                d.set(max(d.double(forKey:prefix+".retry"),Date().timeIntervalSince1970+60),forKey:prefix+".retry")
                d.set(0,forKey:prefix+".failures")
            }
            throw Failure()
        }
    }
    struct Failure: LocalizedError {
        var errorDescription: String? { "两条线路都未获取到媒体，请检查作品是否公开或稍后重试。" }
    }
    final class NoRedirect: NSObject, URLSessionTaskDelegate {
        func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                        newRequest request: URLRequest, completionHandler: @escaping @Sendable (URLRequest?) -> Void) {
            completionHandler(nil)
        }
    }
    static func resolve(_ link: String, primary: () async throws -> Object) async throws -> Object {
        try await resolve(link, primary:primary, fallback: { try await $0.fetch() })
    }
    static func resolve(_ link: String, primary: () async throws -> Object,
                        fallback: (OpenMedia) async throws -> Object) async throws -> Object {
        try Task.checkCancellation()
        guard let route=route(link) else { return try await primary() }
        do {
            let result = try await primary()
            if usable(result) { return result }
        } catch is CancellationError {
            throw CancellationError()
        } catch let error as URLError where error.code == .cancelled {
            throw error
        } catch { try Task.checkCancellation() }
        try Task.checkCancellation()
        return try await fallback(route)
    }
}
