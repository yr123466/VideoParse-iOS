import ActivityKit
import SwiftUI
import WidgetKit

@main
struct ProgressWidget: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: Transfer.self) { context in
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Label("快析 · " + context.state.message, systemImage: "arrow.down.circle.fill")
                    Spacer()
                    Text("\(context.state.done)/\(context.state.count)  ·  \(context.state.percent)%").monospacedDigit()
                }
                ProgressView(value: Double(context.state.percent), total: 100).tint(.mint)
            }.padding().widgetURL(URL(string: "videoparse://downloads"))
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { Label("快析", systemImage: "arrow.down.circle").foregroundStyle(.mint) }
                DynamicIslandExpandedRegion(.trailing) { Text("\(context.state.percent)%") }
                DynamicIslandExpandedRegion(.bottom) {
                    VStack {
                        Text("\(context.state.message) · \(context.state.done)/\(context.state.count)")
                        ProgressView(value: Double(context.state.percent), total: 100).tint(.mint)
                    }
                }
            } compactLeading: {
                Image(systemName: "arrow.down.circle.fill").foregroundStyle(.mint)
            } compactTrailing: {
                Text("\(context.state.percent)%").font(.caption2).monospacedDigit()
            } minimal: {
                ProgressView(value: Double(context.state.percent), total: 100).progressViewStyle(.circular)
            }.widgetURL(URL(string: "videoparse://downloads"))
        }
    }
}
