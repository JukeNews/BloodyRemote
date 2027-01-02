import Foundation
import Network
import UIKit

struct DiscoveredHost: Identifiable, Hashable {
    let id: String
    let name: String
    let ip: String
    let port: Int
    let platform: String
}

struct RemoteDef: Codable, Identifiable {
    struct Row: Codable, Identifiable {
        var id: String { buttons.map(\.id).joined(separator: "|") }
        let buttons: [Btn]
    }
    struct Btn: Codable, Identifiable {
        let id: String
        let label: String
        let action: String
    }
    let id: String
    let name: String
    let category: String
    let description: String
    let kind: String
    let rows: [Row]
}

struct FileEntry: Codable, Identifiable {
    var id: String { path }
    let name: String
    let path: String
    let is_dir: Bool
}

@MainActor
final class PcApi: ObservableObject {
    @Published var hostIp: String = UserDefaults.standard.string(forKey: "pcr_ip") ?? ""
    @Published var hostPort: Int = UserDefaults.standard.integer(forKey: "pcr_port") == 0 ? 9520 : UserDefaults.standard.integer(forKey: "pcr_port")
    @Published var hostName: String = UserDefaults.standard.string(forKey: "pcr_name") ?? "Bloody Remote"
    @Published var token: String = ""
    @Published var wolMac: String = UserDefaults.standard.string(forKey: "pcr_mac") ?? ""
    @Published var online: Bool = false
    @Published var platform: String = "windows"
    @Published var screenW: Int = 1920
    @Published var screenH: Int = 1080
    @Published var remotes: [RemoteDef] = []

    private var udpConn: NWConnection?
    private var udpHostKey: String = ""

    var baseURL: String { "https://\(hostIp):9523" }
    private var session: URLSession?
    private var input = InputCipher()
    @Published var fingerprint = ""
    var code: String {
        stride(from: 0, to: min(20, fingerprint.count), by: 4)
            .map { String(fingerprint.dropFirst($0).prefix(4)) }.joined(separator: " ")
    }

    private func connectTLS() async {
        guard !hostIp.isEmpty, let url = URL(string: baseURL + "/api/health"),
              url.host?.lowercased() == hostIp.lowercased() else { return }
        let host = hostIp
        let probe = HostTrust(host, "")
        let check = URLSession(configuration: .ephemeral, delegate: probe, delegateQueue: nil)
        _ = try? await check.data(for: URLRequest(url: url, timeoutInterval: 4))
        check.invalidateAndCancel()
        guard host == hostIp, !probe.candidate.isEmpty else { return }
        let hash = probe.candidate
        let saved = UserDefaults.standard.dictionary(forKey: "pcr_tls") as? [String:String]
        if saved?["host"] == host && saved?["hash"] == hash {
            token = saved?["token"] ?? ""
            input.reset(token)
        } else { token = "" }
        session?.invalidateAndCancel()
        session = URLSession(configuration: .ephemeral, delegate: HostTrust(host, hash), delegateQueue: nil)
        fingerprint = hash
    }

    func saveHost(ip: String, port: Int, name: String) {
        let changed = hostIp != ip || hostPort != port
        hostIp = ip; hostPort = port; hostName = name.isEmpty ? ip : name
        UserDefaults.standard.set(hostIp, forKey: "pcr_ip")
        UserDefaults.standard.set(hostPort, forKey: "pcr_port")
        UserDefaults.standard.set(hostName, forKey: "pcr_name")
        if changed {
            session?.invalidateAndCancel()
            session = nil
            fingerprint = ""
            saveToken("")
        }
        udpConn?.cancel(); udpConn = nil; udpHostKey = ""
    }

    func saveToken(_ tok: String) {
        token = tok
        input.reset(tok)
        UserDefaults.standard.removeObject(forKey: "pcr_token")
        UserDefaults.standard.set(["host":hostIp, "hash":fingerprint, "token":tok], forKey:"pcr_tls")
    }

    func saveMac(_ mac: String) {
        wolMac = mac.trimmingCharacters(in: .whitespacesAndNewlines)
        UserDefaults.standard.set(wolMac, forKey: "pcr_mac")
    }

    func sendUdpInput(kind: Character, a: Int, b: Int) {
        guard token.count == 64 else {
            if kind == "M" { Task { await post("/api/input/mouse/move", ["dx": a, "dy": b]) } }
            else if kind == "S" { Task { await post("/api/input/mouse/scroll", ["dx": a, "dy": b]) } }
            return
        }
        if udpConn == nil || udpHostKey != hostIp {
            udpConn?.cancel()
            let conn = NWConnection(host: NWEndpoint.Host(hostIp), port: 9522, using: .udp)
            conn.start(queue: .global(qos: .userInteractive))
            udpConn = conn
            udpHostKey = hostIp
        }
        guard let packet = try? input.packet(kind, a, b) else { return }
        udpConn?.send(content: packet, completion: .idempotent)
    }

    nonisolated func discoverLan(timeout: TimeInterval = 0.9) async -> [DiscoveredHost] {
        await withCheckedContinuation { cont in
            DispatchQueue.global(qos: .userInitiated).async {
                var results: [DiscoveredHost] = []
                let fd = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
                guard fd >= 0 else { cont.resume(returning: []); return }
                defer { close(fd) }
                var one: Int32 = 1
                setsockopt(fd, SOL_SOCKET, SO_BROADCAST, &one, socklen_t(MemoryLayout<Int32>.size))
                var tv = timeval(tv_sec: 0, tv_usec: 350_000)
                setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &tv, socklen_t(MemoryLayout<timeval>.size))

                var dst = sockaddr_in()
                dst.sin_family = sa_family_t(AF_INET)
                dst.sin_port = UInt16(9521).bigEndian
                dst.sin_addr.s_addr = INADDR_BROADCAST
                let payload = Array("PCREMOTE_DISCOVER".utf8)
                withUnsafePointer(to: &dst) {
                    $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { sa in
                        _ = sendto(fd, payload, payload.count, 0, sa, socklen_t(MemoryLayout<sockaddr_in>.size))
                    }
                }

                let deadline = Date().addingTimeInterval(timeout)
                var buf = [UInt8](repeating: 0, count: 512)
                while Date() < deadline {
                    var from = sockaddr_in()
                    var flen = socklen_t(MemoryLayout<sockaddr_in>.size)
                    let r = withUnsafeMutablePointer(to: &from) {
                        $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { sa in
                            recvfrom(fd, &buf, buf.count, 0, sa, &flen)
                        }
                    }
                    if r <= 0 { break }
                    let data = Data(buf[0..<r])
                    if let j = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                       (j["service"] as? String) == "pc-remote" {
                        let ip = String(cString: inet_ntoa(from.sin_addr))
                        let name = (j["name"] as? String) ?? ip
                        let port = (j["port"] as? Int) ?? 9520
                        let plat = (j["platform"] as? String) ?? "pc"
                        let h = DiscoveredHost(id: "\(ip):\(port)", name: name, ip: ip, port: port, platform: plat)
                        if !results.contains(h) { results.append(h) }
                    }
                }
                cont.resume(returning: results)
            }
        }
    }

    func sendWakeOnLan(mac: String) -> Bool {
        let clean = mac.replacingOccurrences(of: ":", with: "").replacingOccurrences(of: "-", with: "").trimmingCharacters(in: .whitespaces)
        guard clean.count == 12 else { return false }
        var bytes: [UInt8] = []
        for i in stride(from: 0, to: 12, by: 2) {
            let s = clean.index(clean.startIndex, offsetBy: i)
            let e = clean.index(s, offsetBy: 2)
            guard let b = UInt8(clean[s..<e], radix: 16) else { return false }
            bytes.append(b)
        }
        var magic = [UInt8](repeating: 0xFF, count: 6)
        for _ in 0..<16 { magic.append(contentsOf: bytes) }
        let fd = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP)
        guard fd >= 0 else { return false }
        defer { close(fd) }
        var one: Int32 = 1
        setsockopt(fd, SOL_SOCKET, SO_BROADCAST, &one, socklen_t(MemoryLayout<Int32>.size))
        var dst = sockaddr_in()
        dst.sin_family = sa_family_t(AF_INET)
        dst.sin_port = UInt16(9).bigEndian
        dst.sin_addr.s_addr = INADDR_BROADCAST
        let sent = withUnsafePointer(to: &dst) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) { sa in
                sendto(fd, magic, magic.count, 0, sa, socklen_t(MemoryLayout<sockaddr_in>.size))
            }
        }
        return sent == magic.count
    }

    func requestJSON(_ method: String, _ path: String, body: [String: Any]? = nil, includeAuth: Bool = true) async -> [String: Any]? {
        guard !hostIp.isEmpty, let url = URL(string: baseURL + path) else { return nil }
        var req = URLRequest(url: url, timeoutInterval: 4)
        req.httpMethod = method
        if includeAuth && !token.isEmpty { req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        if let body {
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = try? JSONSerialization.data(withJSONObject: body)
        }
        guard let (data, _) = try? await session?.data(for: req) else { return nil }
        return (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
    }

    func post(_ path: String, _ body: [String: Any]) async { _ = await requestJSON("POST", path, body: body) }

    func runAction(_ action: String) {
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        Task { await post("/api/remotes/run", ["remote_id": "ios", "action": action]) }
    }

    func sendText(_ text: String) {
        guard !text.isEmpty else { return }
        Task { await post("/api/input/text", ["text": text]) }
    }

    func refreshHealth() async {
        await connectTLS()
        guard let j = await requestJSON("GET", "/api/health", includeAuth: false), (j["ok"] as? Bool) == true else {
            online = false
            return
        }
        online = true
        screenW = (j["screen_width"] as? Int) ?? 1920
        screenH = (j["screen_height"] as? Int) ?? 1080
        platform = (j["platform"] as? String) ?? "windows"
        if let h = j["hostname"] as? String, !h.isEmpty { hostName = h }
        await loadRemotes()
    }

    func pair(pin: String) async -> Bool {
        let original = session
        guard pin.count == 6, !fingerprint.isEmpty,
              let j = await requestJSON("POST", "/api/pair", body: ["pin": pin, "device": UIDevice.current.name], includeAuth: false),
              (j["ok"] as? Bool) == true, let tok = j["token"] as? String, original === session else { return false }
        saveToken(tok)
        await loadRemotes()
        return true
    }

    func loadRemotes() async {
        guard !token.isEmpty, let url = URL(string: baseURL + "/api/remotes") else { return }
        var req = URLRequest(url: url, timeoutInterval: 4)
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        guard let (data, _) = try? await session?.data(for: req) else { return }
        struct Wrap: Codable { let remotes: [RemoteDef] }
        if let w = try? JSONDecoder().decode(Wrap.self, from: data) { remotes = w.remotes }
    }

    func fetchScreenFrame(width: Int, quality: Int) async -> UIImage? {
        guard !hostIp.isEmpty, !token.isEmpty,
              let url = URL(string: "\(baseURL)/api/screen/frame?w=\(width)&q=\(quality)&t=\(Int(Date().timeIntervalSince1970 * 1000))") else { return nil }
        var req = URLRequest(url: url, timeoutInterval: 4)
        req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        guard let (data, resp) = try? await session?.data(for: req),
              (resp as? HTTPURLResponse)?.statusCode == 200 else { return nil }
        return UIImage(data: data)
    }

    func isTextCursor() async -> Bool {
        guard let j = await requestJSON("GET", "/api/screen/meta") else { return false }
        return (j["is_text_cursor"] as? Bool) == true
    }
}
