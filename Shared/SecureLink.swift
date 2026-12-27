import Foundation

extension String {
    var upgradedLink: String {
        guard prefix(7).lowercased() == "http://" else { return self }
        return "https://" + dropFirst(7)
    }
    var secureURL: URL? {
        guard let value = URL(string: upgradedLink), value.scheme?.lowercased() == "https",
              value.host != nil else { return nil }
        return value
    }
}


enum ResolverEndpoint {
    static var bundled: String {
        Bundle.main.object(forInfoDictionaryKey: "ResolverOrigin") as? String ?? ""
    }

    static func valid(_ raw: String) -> Bool {
        guard let c = URLComponents(string: raw), c.scheme == "https",
              let host = c.host, !host.isEmpty, !host.contains("$"),
              c.user == nil, c.password == nil, c.query == nil, c.fragment == nil,
              c.path.isEmpty || c.path == "/" else { return false }
        return true
    }

    static func request(origin: String, link: String, original: Bool) -> URLRequest? {
        guard valid(origin), let root = URL(string: origin) else { return nil }
        let endpoint = root.appendingPathComponent("api").appendingPathComponent(original ? "dyjx" : "svparse")
        var request = URLRequest(url: endpoint, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 32)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        request.httpBody = try? JSONEncoder().encode(["url": link])
        return request
    }
}
