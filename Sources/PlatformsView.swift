import SwiftUI

struct PlatformsView: View {
    @Environment(\.dismiss) private var closePlatforms

    @EnvironmentObject private var store: AppStore
    @State private var query = ""
    @State private var detail: PlatformInfo?

    private var platforms: [PlatformInfo] {
        let base = SupportedPlatforms.display
        guard !query.trimmingCharacters(in: .whitespaces).isEmpty else { return base }
        return base.filter { p in
            p.name.localizedCaseInsensitiveContains(query)
                || p.enName.localizedCaseInsensitiveContains(query)
                || p.id.localizedCaseInsensitiveContains(query)
                || p.formats.joined().localizedCaseInsensitiveContains(query)
        }
    }

    var body: some View {
        List(platforms) { platform in
            Button { detail = platform } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 5) {
                        Text(platform.name).font(.headline)
                        Text(platform.formats.joined(separator: " · ")).font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(.secondary)
                }.padding(.vertical, 6).contentShape(Rectangle())
            }.buttonStyle(.plain)
            .swipeActions { Button("试用") { test(platform) }.tint(.blue) }
        }
        .scrollContentBackground(.hidden)
        .searchable(text: $query, prompt: "平台或格式")
        .overlay { if platforms.isEmpty { ContentUnavailableView.search(text: query) } }
        .sheet(item: $detail) { platform in
            PlatformDetailSheet(platform: platform) {
                detail = nil
                test(platform)
            }
            .environmentObject(store)
        }
    }

    private func test(_ platform: PlatformInfo) {
        if platform.sampleUrl.contains("xxxx") {
            store.showToast("该平台示例链接为占位符，请粘贴真实分享链接")
            return
        }
        closePlatforms()
        store.inputText = platform.sampleUrl
        store.selectedTab = 0
        store.parse(platform.sampleUrl)
    }
}

// MARK: - 平台卡片

struct PlatformDetailSheet: View {

    let platform: PlatformInfo
    let onTest: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 11) {
                    Text(platform.emoji)
                        .font(.system(size: 26))
                        .frame(width: 52, height: 52)
                        .background(platform.color.opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 15, style: .continuous))

                    VStack(alignment: .leading, spacing: 2) {
                        Text(platform.name)
                            .font(.system(size: 18, weight: .bold))
                            .foregroundColor(Theme.textPrimary)
                        Text(platform.enName)
                            .font(.system(size: 11))
                            .foregroundColor(Theme.textSecondary)
                    }
                    Spacer()
                }

                CardBox(padding: 14) {
                    VStack(alignment: .leading, spacing: 9) {
                        SectionTitle(icon: "sparkles", title: "支持的格式", tint: platform.color)
                        HStack(spacing: 6) {
                            ForEach(platform.formats, id: \.self) { format in
                                Text(format)
                                    .font(.system(size: 10, weight: .medium))
                                    .foregroundColor(platform.color)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(platform.color.opacity(0.10))
                                    .clipShape(Capsule())
                            }
                            Spacer(minLength: 0)
                        }
                    }
                }

                CardBox(padding: 14) {
                    VStack(alignment: .leading, spacing: 8) {
                        SectionTitle(icon: "lightbulb", title: "使用提示", tint: Theme.amber)
                        Text(platform.tips)
                            .font(.system(size: 11.5))
                            .foregroundColor(Theme.textSecondary)
                            .fixedSize(horizontal: false, vertical: true)
                        Text("示例：\(platform.sampleUrl)")
                            .font(.system(size: 9.5))
                            .foregroundColor(Theme.textTertiary)
                            .lineLimit(3)
                            .padding(9)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(Theme.surfaceAlt)
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                    }
                }

                Button {
                    dismiss()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
                        onTest()
                    }
                } label: {
                    Text("用示例链接测试解析")
                }
                .buttonStyle(PrimaryActionStyle())

                Spacer(minLength: 0)
            }
            .padding(18)
        }
        .background(Color.clear)
    }
}

