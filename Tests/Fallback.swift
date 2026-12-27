import Foundation

func verifyFallback() async throws {
    typealias JSON = [String:Any]
    let input = "https://x.com/demo/status/123?s=46"
    guard let x = OpenMedia.route(input), let note = OpenMedia.route("https://xhslink.com/o/demo") else { fatalError() }
    precondition(x.endpoint.path == "/2/status/123")
    precondition(OpenMedia.route("https://x.com.fake.example/u/status/123") == nil)
    precondition(OpenMedia.route("https://example.org/x.com/demo/status/123") == nil)
    precondition(OpenMedia.route("https://x.com/user/status/abc") == nil)
    let v: JSON = ["formats":[
        ["container":"mp4","url":"https://video.twimg.com/a.mp4","bitrate":200000],
        ["container":"m3u8","url":"https://video.twimg.com/b.m3u8"],
        ["container":"mp4","url":"https://video.twimg.com/c.mp4","bitrate":1280000]
    ] as [JSON]]
    let obj: JSON = ["code":200,"status":["id":"123","media":["videos":[v]],"author":["name":"test"]] as JSON]
    let value = x.normalize(obj)?["data"] as? JSON
    precondition(value?["url"] as? String == "https://video.twimg.com/c.mp4")
    precondition((value?["video_backup"] as? [JSON])?.count == 2)
    precondition(OpenMedia.post("124").normalize(obj) == nil)
    let root: JSON = ["code":200,"data":["images":["https://sns-img.xhscdn.com/1","https://notexample.org/a"],"live_photo":[["image":"https://sns-img.xhscdn.com/1","video":"http://sns-video.xhscdn.com/2"]]] as JSON]
    let data = note.normalize(root)?["data"] as? JSON
    precondition(data?["type"] as? String == "live")
    precondition((data?["images"] as? [String])?.count == 1)
    precondition((data?["live_photo"] as? [JSON])?.first?["video"] as? String == "https://sns-video.xhscdn.com/2")
    precondition(!OpenMedia.usable(["code":404]))
    precondition(!OpenMedia.usable(["code":200,"data":["cover":"https://example.org/post.jpg"]]))
    let first = try await OpenMedia.resolve(input) { ["code":200,"data":["url":"https://example.org/primary.mp4"]] }
    precondition((first["data"] as? JSON)?["url"] as? String == "https://example.org/primary.mp4")
    let cdn = URL(string:"https://v.xhscdn.com/clip.mp4?q=1")!
    var req = URLRequest(url:cdn)
    OpenMedia.prepareDownload(&req)
    precondition(req.value(forHTTPHeaderField:"Range") == "bytes=0-")
    req.setValue("bytes=5-",forHTTPHeaderField:"Range")
    OpenMedia.prepareDownload(&req)
    precondition(req.value(forHTTPHeaderField:"Range") == "bytes=5-")
    let partial = HTTPURLResponse(url:cdn,statusCode:206,httpVersion:nil,headerFields:["Content-Range":"bytes 0-31/32"])!
    precondition(!OpenMedia.completeDownload(partial,bytes:0))
    precondition(!OpenMedia.completeDownload(partial,bytes:16))
    precondition(OpenMedia.completeDownload(partial,bytes:32))
    var attempts = 0
    func rescue(_ route: OpenMedia) async throws -> JSON {
        attempts += 1
        precondition(route == x)
        return route.normalize(obj)!
    }
    let business = try await OpenMedia.resolve(input, primary: { ["code":404] }, fallback: rescue)
    precondition(OpenMedia.usable(business))
    let empty = try await OpenMedia.resolve(input, primary: { ["code":200,"data":["cover":"https://example.org/cover.jpg"]] }, fallback: rescue)
    precondition(OpenMedia.usable(empty))
    let timeout = try await OpenMedia.resolve(input, primary: { throw URLError(.timedOut) }, fallback: rescue)
    precondition(OpenMedia.usable(timeout))
    let primary = try await OpenMedia.resolve(input, primary: { first }, fallback: rescue)
    precondition((primary["data"] as? JSON)?["url"] as? String == "https://example.org/primary.mp4")
    let other = try await OpenMedia.resolve("https://v.kuaishou.com/test", primary: { ["code":404] }, fallback: rescue)
    precondition(other["code"] as? Int == 404)
    do {
        _ = try await OpenMedia.resolve(input, primary: { throw CancellationError() }, fallback: rescue)
        fatalError("cancelled request should stop")
    } catch is CancellationError {}
    precondition(attempts == 3)
    precondition(OpenMedia.display("Network unavailable api.fxtwitter.com",fallback:"error") == "error")
    print("Primary, 404, empty, timeout, cancellation and open fallback normalization passed")
}
