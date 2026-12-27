import AppKit
import WebKit
@main struct Smoke {
    @MainActor static func main() async throws {
        _ = NSApplication.shared
        try await verifyFallback()
        precondition(WebRoute.preferred(.red) == [.second, .first])
        precondition(WebRoute.preferred(.ks) == [.first, .second])
        precondition(WebRoute.preferred(nil).isEmpty)
        for site in WebRoute.allCases {
            precondition(WebRoute.clean(site.address.host).isEmpty)
            precondition(!site.label.contains("."))
        }
        precondition(LocalPlatform.match("https://evilx.com/") == nil)
        precondition(!LocalForm.valid(URL(string:"http://example.org")!))
        precondition(!LocalForm.valid(URL(string:"https://user:pass@example.org")!))
        precondition(!LocalForm.valid(URL(string:"https://127.0.0.1/test")!))
        let blocked = LocalForm(URL(string:"https://example.org/")!)
        do {
            _ = try await blocked.run("https://x.com/test",fixture:"<div>验证码</div>")
            fatalError("challenge incorrectly accepted")
        } catch let e as LocalForm.Failure {
            precondition(e.message.contains("验证"))
            print("Challenge stop OK")
        }
        let api = LocalForm(URL(string:"https://example.org/")!)
        let items = try await api.run("https://x.com/test", fixture: """
        <input type=url><button onclick="respond()">解析下载</button>
        <script>
        async function respond(){
          const response=new Response(JSON.stringify({data:{title:'demo',author:{name:'sample'},
            token:'omit',videos:[{url:'https://cdn.example.org/demo',quality:'720p'}],
            images:['https://cdn.example.org/demo.png','http://example.org/unsafe.png']}}),
            {headers:{'Content-Type':'application/json'}});
          Object.defineProperty(response,'url',{value:'https://example.org/result'});
          await response.json();
        }
        </script>
        """)
        precondition(items.count == 2 && items[0]["author"] == "sample" && items[0]["token"] == nil)
        print("JSON media OK")
        for host in ["v.douyin.com","xhslink.com","v.kuaishou.com","x.com"] {
            let link = "https://"+host+"/test"
            precondition(LocalPlatform.match(link) != nil)
            let form = LocalForm(URL(string:"https://example.org/")!)
            let rows = try await form.run(link, fixture: """
            <input type=url><button onclick="if(document.querySelector('input').value==='\(link)') document.querySelector('#result').innerHTML='<a download href=https://example.org/test.mp4>720p</a><a download data-media=image href=https://example.org/test.jpg>图片</a>'">解析下载</button>
            <div id=result></div>
            """)
            precondition(rows.count == 2 && rows[0]["quality"] == "720p" && rows[1]["mediaType"] == "image")
            print("Fixture OK",host)
        }
    }
}
