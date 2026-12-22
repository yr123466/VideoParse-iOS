import ActivityKit

struct Transfer: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var done: Int
        var count: Int
        var percent: Int
        var message: String
    }
}
