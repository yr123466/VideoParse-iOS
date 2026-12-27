import SwiftUI
import UIKit

struct RootView: View {

    @EnvironmentObject private var store: AppStore
    @EnvironmentObject private var downloads: DownloadManager
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        TabView(selection: $store.selectedTab) {
            Tab("解析", systemImage: "link", value: 0) {
                NavigationStack {
                    ParseView()
                        .background(Theme.meshBackground)
                        .navigationTitle("快析")
                }.id(store.parseRootID)
            }
            Tab("素材", systemImage: "square.grid.2x2", value: 1) {
                NavigationStack {
                    LibraryView()
                        .background(Theme.meshBackground)
                        .navigationTitle("素材库")
                }
            }
            Tab("下载", systemImage: "arrow.down.circle", value: 2) {
                NavigationStack {
                    TransferCenter()
                        .background(Theme.meshBackground)
                        .navigationTitle("下载")
                }
            }
            Tab("设置", systemImage: "gearshape", value: 3) {
                NavigationStack {
                    SettingsView()
                        .background(Theme.meshBackground)
                        .navigationTitle("设置")
                }
            }
        }
        .tabViewStyle(.sidebarAdaptable)
        .tabBarMinimizeBehavior(.onScrollDown)
        .onOpenURL { url in
            if url.scheme == "videoparse" && url.host == "downloads" { store.selectedTab = 2 }
        }
        .safeAreaInset(edge: .bottom) {
            if !downloads.items.isEmpty && !downloads.finished && store.selectedTab != 2 {
                Button { downloads.isVisible = true } label: {
                    HStack {
                        Image(systemName: "arrow.down.circle.fill")
                        ProgressView(value: downloads.overall)
                        Text(downloads.overall, format: .percent.precision(.fractionLength(0)))
                    }.padding(.horizontal, 16).padding(.vertical, 12)
                }.glassEffect(.regular.interactive()).padding(.horizontal)
            }
        }
        .overlay {
            if store.showUpdate, let info = store.pendingUpdate {
                ZStack {
                    Color.black.opacity(0.38)
                        .ignoresSafeArea()
                        .onTapGesture { store.dismissUpdate() }

                    UpdateAlertCard(info: info)
                        .environmentObject(store)
                        .transition(.scale(scale: 0.94).combined(with: .opacity))
                }
                .zIndex(200)
            }
        }
        .overlay(alignment: .top) {
            if let toast = store.toast {
                ToastBanner(text: toast, isError: store.toastIsError)
                    .padding(.top, 8)
                    .transition(.move(edge: .top).combined(with: .opacity))
                    .zIndex(100)
                    .padding(.horizontal, 6)
            }
        }
        .sheet(isPresented: $store.showDisclaimer) {
            DisclaimerSheet()
                .environmentObject(store)
        }
        .sheet(isPresented: $downloads.isVisible) {
            DownloadSheet()
                .environmentObject(downloads)
                .environmentObject(store)
        }
        .sheet(item: $downloads.sharePayload) { payload in
            ShareSheet(items: payload.items)
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                store.checkClipboard()
            }
        }
        .onAppear {
            store.checkClipboard()
        }
    }

}
