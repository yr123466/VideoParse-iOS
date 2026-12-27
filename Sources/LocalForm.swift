import WebKit

enum LocalPlatform: String, CaseIterable {
    case dy = "抖音", red = "小红书", ks = "快手", x = "X"
    var domains: [String] {
        switch self {
        case .dy: return ["douyin.com","iesdouyin.com","douyinvod.com","douyinpic.com"]
        case .red: return ["xiaohongshu.com","xhslink.com","xhscdn.com"]
        case .ks: return ["kuaishou.com","gifshow.com","kwai.com","ksapisrv.com","kwaicdn.com","yximgs.com"]
        case .x: return ["x.com","twitter.com","t.co","twimg.com"]
        }
    }
    static func match(_ link: String) -> Self? {
        guard let h = URL(string: link)?.host?.lowercased() else { return nil }
        return allCases.first { p in p.domains.contains { h == $0 || h.hasSuffix("." + $0) } }
    }
}

@MainActor final class LocalForm: NSObject, WKNavigationDelegate {
    let web: WKWebView
    let origin: URL
    var error: String?
    init(_ site: URL) {
        origin = site
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .nonPersistent()
        config.preferences.javaScriptCanOpenWindowsAutomatically = false
        config.mediaTypesRequiringUserActionForPlayback = .all
        web = WKWebView(frame: .zero, configuration: config)
        super.init()
        web.navigationDelegate = self
    }
    static func valid(_ url: URL) -> Bool {
        guard url.scheme == "https", url.user == nil, url.password == nil,
              url.port == nil || url.port == 443, let h = url.host,
              h.contains("."), h.last?.isLetter == true,
              !h.hasSuffix(".local"), !h.hasSuffix(".localhost") else { return false }
        return true
    }
    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction,
                 decisionHandler: @escaping @MainActor (WKNavigationActionPolicy) -> Void) {
        guard action.targetFrame?.isMainFrame == true, let u = action.request.url,
              Self.valid(u), u.host == origin.host, !action.shouldPerformDownload else {
            decisionHandler(.cancel)
            return
        }
        decisionHandler(.allow)
    }
    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError e: Error) {
        error = "网页无法连接"
    }
    func run(_ link: String, fixture: String? = nil) async throws -> [[String:String]] {
        defer { web.stopLoading() }
        if let fixture { web.loadHTMLString(fixture, baseURL: origin) }
        else { web.load(URLRequest(url: origin, timeoutInterval: 12)) }
        let until = Date().addingTimeInterval(40)
        var sent = false
        var last = [[String:String]]()
        var stable = 0
        while Date() < until {
            try await Task.sleep(nanoseconds: 350_000_000)
            if let error { throw Failure(error) }
            if web.isLoading { continue }
            guard web.url?.host == origin.host else { continue }
            let reply = try await web.callAsyncJavaScript(Self.script, arguments: ["link":link,"sent":sent], in: nil, contentWorld: .defaultClient)
            if let status = reply as? String {
                if status == "blocked" { throw Failure("需要验证或登录，已停止") }
                if status == "failed" { throw Failure("网站未能解析这条分享链接") }
                if status == "sent" { sent = true }
                continue
            }
            guard let rows = reply as? [[String:String]], !rows.isEmpty else { continue }
            stable = rows == last ? stable + 1 : 0
            last = rows
            if stable >= 2 { return rows }
        }
        throw Failure(sent ? "未收到可用媒体" : "未找到匹配表单")
    }
    struct Failure: LocalizedError {
        let message: String
        init(_ value: String) { message = value }
        var errorDescription: String? { message }
    }
    static let script = #"""
    if (/验证码|请先登录|verify you are human|sign in to continue/i.test(document.body.innerText) ||
        document.querySelector('iframe[src*="captcha"],iframe[src*="challenges.cloudflare"]')) return 'blocked';
    const rows = () => Array.from(document.querySelectorAll(
        'video[src],video source[src],a[download],.result a[href],#result a[href],.result img[src],#result img[src],[data-media][href]'
    )).slice(0,80).map(n=>({
        url:n.href||n.src||'', kind:n.tagName==='IMG'?'image':(n.dataset.media||'video'),
        quality:(n.dataset.quality||n.innerText||'').trim().slice(0,24),
        cover:n.poster||n.closest('video')?.poster||'',
        title:(document.querySelector('[data-title]')?.dataset.title||'').slice(0,180),
        author:(document.querySelector('[data-author]')?.dataset.author||'').slice(0,60)
    })).filter(r=>r.url.startsWith('https://'));
    if(sent && document.querySelector('[role="alert"]')?.innerText.match(/解析失败|未找到作品|视频不存在|不含视频/)) return "failed";
    if(sent) return rows().filter(r=>!(window.beforeLinks||[]).includes(r.url));
    if(document.querySelector('input[type=password]')) return 'blocked';
    const field=Array.from(document.querySelectorAll('input[type=url],input[type=text],input:not([type]),textarea'))
        .find(n=>!n.disabled && !n.readOnly && n.getClientRects().length && /url|link|链接|地址|粘贴/i.test(n.placeholder+' '+n.name+' '+n.id+' '+n.type));
    if(!field) return 'wait';
    const submit=Array.from((field.form||document).querySelectorAll('button,input[type=submit]'))
        .find(n=>n.getClientRects().length && /^(解析|解析下载|开始解析|下载|提取|parse|download|extract)$/i.test((n.innerText||n.value||'').trim()));
    if(!submit) return 'wait';
    window.beforeLinks=rows().map(r=>r.url);
    Object.getOwnPropertyDescriptor(Object.getPrototypeOf(field),'value').set.call(field,link);
    for(const type of ['input','change']) field.dispatchEvent(new Event(type,{bubbles:true}));
    if(submit.disabled) return 'wait';
    submit.click();
    return 'sent';
    """#
}
