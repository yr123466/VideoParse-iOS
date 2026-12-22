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
