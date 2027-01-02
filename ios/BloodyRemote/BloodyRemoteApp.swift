import SwiftUI
import UIKit

private let kObsidian = Color(red: 11/255, green: 13/255, blue: 18/255)
private let kSurface  = Color(red: 19/255, green: 22/255, blue: 30/255)
private let kCrimson  = Color(red: 225/255, green: 29/255, blue: 72/255)

private let defaultLanguage = Locale.preferredLanguages.first?.hasPrefix("es") == true ? "es" : "en"

@main
struct BloodyRemoteApp: App {
    @StateObject private var api = PcApi()
    @AppStorage("language") private var language = defaultLanguage
    var body: some Scene {
        WindowGroup {
            ContentView(api: api)
                .environment(\.locale, Locale(identifier: language))
                .preferredColorScheme(.dark)
        }
    }
}

struct ContentView: View {
    @ObservedObject var api: PcApi
    @State private var showConnect = false
    @State private var pinSheet = false
    @State private var pinText = ""
    @State private var fsMirror = false

    var body: some View {
        ZStack {
            VStack(spacing: 0) {
                header
                TabView {
                    TouchpadTab(api: api).tabItem { Label("Touchpad", systemImage: "hand.point.up.left") }
                    RemotesTab(api: api).tabItem { Label("Remotes", systemImage: "slider.horizontal.3") }
                    FilesTab(api: api).tabItem { Label("Files", systemImage: "folder") }
                    ScreenTab(api: api, fsMirror: $fsMirror).tabItem { Label("Screen", systemImage: "display") }
                    SystemTab(api: api, showConnect: $showConnect, pinSheet: $pinSheet).tabItem { Label("Settings", systemImage: "gearshape") }
                }
                .tint(kCrimson)
            }
            .background(kObsidian.ignoresSafeArea())

            if fsMirror {
                ScreenMirrorView(api: api, isFullscreen: $fsMirror)
            }
        }
        .task { await api.refreshHealth() }
        .sheet(isPresented: $showConnect) { ConnectSheet(api: api, pinSheet: $pinSheet) }
        .onChange(of: api.fingerprint) { hash in
            if !hash.isEmpty && api.token.isEmpty { pinSheet = true }
        }
        .alert("Check host TLS before pairing", isPresented: $pinSheet) {
            TextField("6-digit PIN", text: $pinText).keyboardType(.numberPad)
            Button("Codes match — Pair") { Task { _ = await api.pair(pin: pinText); pinText = "" } }
                .disabled(api.fingerprint.isEmpty)
            Button("Cancel", role: .cancel) { pinText = "" }
        } message: {
            Text(verbatim: api.code.isEmpty ? "Connect to an encrypted host first." : "Compare with your PC tray or console: " + api.code)
        }
    }

    private var header: some View {
        HStack(spacing: 10) {
            Image("BloodWifi")
                .resizable()
                .scaledToFit()
                .frame(width: 26, height: 26)
            Circle()
                .fill(api.online ? Color.green : kCrimson)
                .frame(width: 9, height: 9)
            VStack(alignment: .leading, spacing: 1) {
                Text(api.hostName).font(.headline).foregroundColor(.white)
                (api.online ? Text(verbatim: "\(api.hostIp) · \(api.platform) · \(api.screenW)×\(api.screenH)") : Text("Offline — tap Connect"))
                    .font(.caption2).foregroundColor(.gray)
            }
            Spacer()
            Button("Connect") { showConnect = true }
                .font(.caption.bold())
                .padding(.horizontal, 12).padding(.vertical, 7)
                .background(kCrimson).foregroundColor(.white).cornerRadius(10)
        }
        .padding(.horizontal, 14).padding(.vertical, 10)
        .background(kSurface)
    }
}

struct TouchpadTab: View {
    @ObservedObject var api: PcApi
    @State private var lastPt: CGPoint?
    @State private var textInput = ""

    var body: some View {
        VStack(spacing: 10) {
            RoundedRectangle(cornerRadius: 18)
                .fill(kSurface)
                .overlay(Text("Trackpad · Drag to move · Tap to click").font(.caption).foregroundColor(.gray))
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { v in
                            if let p = lastPt {
                                let dx = Int((v.location.x - p.x) * 1.7)
                                let dy = Int((v.location.y - p.y) * 1.7)
                                if dx != 0 || dy != 0 { api.sendUdpInput(kind: "M", a: dx, b: dy) }
                            }
                            lastPt = v.location
                        }
                        .onEnded { v in
                            if abs(v.translation.width) < 4 && abs(v.translation.height) < 4 {
                                api.sendUdpInput(kind: "B", a: 0, b: 0)
                            }
                            lastPt = nil
                        }
                )
            HStack(spacing: 8) {
                padBtn("Left") { api.sendUdpInput(kind: "B", a: 0, b: 0) }
                padBtn("Middle") { api.sendUdpInput(kind: "B", a: 2, b: 0) }
                padBtn("Right") { api.sendUdpInput(kind: "B", a: 1, b: 0) }
            }
            HStack(spacing: 8) {
                TextField("Type to PC...", text: $textInput)
                    .textFieldStyle(.roundedBorder)
                    .onSubmit { api.sendText(textInput); textInput = "" }
                Button("Send") { api.sendText(textInput); textInput = "" }
                    .buttonStyle(.borderedProminent).tint(kCrimson)
            }
            HStack(spacing: 6) {
                ForEach([("Esc","key:esc"),("Tab","key:tab"),("⌫","key:backspace"),("↵","key:enter")], id: \.0) { l, a in
                    padBtn(l) { api.runAction(a) }
                }
            }
        }
        .padding(12).background(kObsidian)
    }

    private func padBtn(_ t: String, action: @escaping () -> Void) -> some View {
        Button(LocalizedStringKey(t), action: action)
            .font(.subheadline.bold())
            .frame(maxWidth: .infinity).padding(.vertical, 12)
            .background(kSurface).foregroundColor(.white).cornerRadius(12)
    }
}

struct RemotesTab: View {
    @ObservedObject var api: PcApi
    var body: some View {
        NavigationStack {
            List(api.remotes.filter { $0.kind == "grid" }) { r in
                NavigationLink(destination: RemoteDetailView(api: api, remote: r)) {
                    VStack(alignment: .leading) {
                        Text(LocalizedStringKey(r.name)).font(.headline)
                        Text(LocalizedStringKey(r.description)).font(.caption).foregroundColor(.gray)
                    }
                }
            }
            .scrollContentBackground(.hidden).background(kObsidian)
            .navigationTitle("Remotes")
        }
    }
}

struct RemoteDetailView: View {
    @ObservedObject var api: PcApi
    let remote: RemoteDef
    var body: some View {
        ScrollView {
            VStack(spacing: 10) {
                ForEach(remote.rows) { row in
                    HStack(spacing: 8) {
                        ForEach(row.buttons) { b in
                            Button(LocalizedStringKey(b.label)) { api.runAction(b.action) }
                                .font(.subheadline.bold())
                                .frame(maxWidth: .infinity).padding(.vertical, 14)
                                .background(kSurface).foregroundColor(.white).cornerRadius(12)
                        }
                    }
                }
            }.padding(12)
        }
        .background(kObsidian).navigationTitle(LocalizedStringKey(remote.name))
    }
}

struct FilesTab: View {
    @ObservedObject var api: PcApi
    @State private var curPath = ""
    @State private var parentPath = ""
    @State private var entries: [FileEntry] = []

    var body: some View {
        VStack(spacing: 8) {
            HStack {
                Button("↑ Up") { load(parentPath) }.buttonStyle(.bordered)
                Button("Roots") { load("") }.buttonStyle(.bordered)
                Spacer()
                (curPath.isEmpty ? Text("Roots") : Text(verbatim: curPath)).font(.caption).foregroundColor(.gray).lineLimit(1)
            }.padding(.horizontal, 12).padding(.top, 8)
            List(entries) { e in
                Button {
                    if e.is_dir { load(e.path) }
                    else { Task { await api.post("/api/files/open", ["path": e.path]) } }
                } label: {
                    Label(e.name, systemImage: e.is_dir ? "folder.fill" : "doc.fill")
                        .foregroundColor(.white)
                }
            }.scrollContentBackground(.hidden)
        }
        .background(kObsidian)
        .onAppear { load(curPath) }
    }

    private func load(_ p: String) {
        Task {
            guard let j = await api.requestJSON("POST", "/api/files/list", body: ["path": p]) else { return }
            curPath = (j["path"] as? String) ?? ""
            parentPath = (j["parent"] as? String) ?? ""
            if let arr = j["entries"] as? [[String: Any]] {
                entries = arr.map {
                    FileEntry(name: ($0["name"] as? String) ?? "", path: ($0["path"] as? String) ?? "", is_dir: ($0["is_dir"] as? Bool) == true)
                }
            }
        }
    }
}

struct ScreenTab: View {
    @ObservedObject var api: PcApi
    @Binding var fsMirror: Bool
    var body: some View {
        VStack(spacing: 10) {
            Button("Open Fullscreen Interactive Mirror") { fsMirror = true }
                .font(.headline)
                .frame(maxWidth: .infinity).padding(.vertical, 14)
                .background(kCrimson).foregroundColor(.white).cornerRadius(12)
            ScreenMirrorView(api: api, isFullscreen: .constant(false))
                .clipShape(RoundedRectangle(cornerRadius: 12))
        }
        .padding(12).background(kObsidian)
    }
}

struct SystemTab: View {
    @ObservedObject var api: PcApi
    @Binding var showConnect: Bool
    @Binding var pinSheet: Bool
    @State private var mac = ""
    @State private var shutdownConfirm = false
    @AppStorage("language") private var language = defaultLanguage

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Label("Language", systemImage: "globe")
                    Spacer()
                    Picker("Language", selection: $language) {
                        Text("English").tag("en")
                        Text("Spanish").tag("es")
                    }.pickerStyle(.menu).labelsHidden()
                }
                .padding(12).background(kSurface).cornerRadius(12)

                Text("Connection").font(.subheadline.bold()).foregroundColor(.secondary)
                HStack(spacing: 8) {
                    sysBtn("Scan LAN") { showConnect = true }
                    sysBtn("Pair PIN") { pinSheet = true }
                }
                Divider()
                Text("PC power").font(.subheadline.bold()).foregroundColor(.secondary)
                HStack(spacing: 8) {
                    sysBtn("Lock PC") { api.runAction("power:lock") }
                    sysBtn("Monitor Off") { api.runAction("power:monitor_off") }
                }
                HStack(spacing: 8) {
                    sysBtn("Sleep") { api.runAction("power:sleep") }
                    sysBtn("Hibernate") { api.runAction("power:hibernate") }
                }
                Button("Shut Down") { shutdownConfirm = true }
                    .buttonStyle(.borderedProminent).tint(.red)
                HStack(spacing: 8) {
                    TextField("MAC AA:BB:CC:DD:EE:FF", text: $mac).textFieldStyle(.roundedBorder)
                    Button("Wake-on-LAN") { api.saveMac(mac); _ = api.sendWakeOnLan(mac: mac) }
                        .buttonStyle(.borderedProminent).tint(kCrimson)
                }
                Divider()
                Text("Optional support").font(.subheadline.bold()).foregroundColor(.secondary)
                Link(destination: URL(string: "https://gofund.me/267a0abd9")!) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Help me pay for my medical bills").font(.subheadline.bold()).foregroundColor(.white)
                            Text("Optional GoFundMe support — never required.").font(.caption).foregroundColor(.gray)
                        }
                        Spacer()
                        Text("GoFundMe").font(.caption.bold()).padding(.horizontal, 12).padding(.vertical, 6)
                            .background(Color(red: 0.01, green: 0.66, blue: 0.36)).foregroundColor(.white).clipShape(Capsule())
                    }
                    .padding(12).background(kSurface).cornerRadius(14)
                }
                Link(destination: URL(string: "https://ko-fi.com/juke")!) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Enjoying Bloody Remote?").font(.subheadline.bold()).foregroundColor(.white)
                            Text("Optional support for free open-source development — never required.").font(.caption).foregroundColor(.gray)
                        }
                        Spacer()
                        Text("Ko-fi").font(.caption.bold()).padding(.horizontal, 12).padding(.vertical, 6)
                            .background(Color(red: 1, green: 0.37, blue: 0.36)).foregroundColor(.white).clipShape(Capsule())
                    }
                    .padding(12).background(kSurface).cornerRadius(14)
                }
            }.padding(12)
        }
        .background(kObsidian)
        .onAppear { mac = api.wolMac }
        .alert("Shut down the computer?", isPresented: $shutdownConfirm) {
            Button("Cancel", role: .cancel) {}
            Button("Shut Down", role: .destructive) { api.runAction("power:shutdown") }
        } message: {
            Text("Unsaved work may be lost.")
        }
    }

    private func sysBtn(_ t: String, action: @escaping () -> Void) -> some View {
        Button(LocalizedStringKey(t), action: action)
            .font(.subheadline.bold()).frame(maxWidth: .infinity).padding(.vertical, 13)
            .background(kSurface).foregroundColor(.white).cornerRadius(12)
    }
}

struct ConnectSheet: View {
    @ObservedObject var api: PcApi
    @Binding var pinSheet: Bool
    @Environment(\.dismiss) private var dismiss
    @State private var hosts: [DiscoveredHost] = []
    @State private var manualIp = ""

    var body: some View {
        NavigationStack {
            List {
                Section("Discovered on LAN (Windows / Mac / Linux / Pi)") {
                    ForEach(hosts) { h in
                        Button("\(h.name) (\(h.platform) · \(h.ip):\(h.port))") {
                            api.saveHost(ip: h.ip, port: h.port, name: h.name)
                            Task { await api.refreshHealth() }
                            dismiss()
                        }
                    }
                }
                Section("Manual IP") {
                    TextField("192.168.x.x", text: $manualIp)
                    Button("Connect") {
                        api.saveHost(ip: manualIp, port: 9523, name: manualIp)
                        Task { await api.refreshHealth() }
                        dismiss()
                    }
                    Button("Enter 6-digit Pairing PIN") { dismiss(); pinSheet = true }
                }
            }
            .navigationTitle("Connect")
            .task { manualIp = api.hostIp; hosts = await api.discoverLan() }
        }
    }
}
