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
    print("Primary and open fallback normalization passed")
}
