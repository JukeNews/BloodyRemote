import Foundation
import CryptoKit
import Security

final class HostTrust: NSObject, URLSessionTaskDelegate, @unchecked Sendable {
    let host: String
    let fingerprint: String
    private let lock = NSLock()
    private var observed = ""
    var candidate: String {
        lock.lock()
        defer { lock.unlock() }
        return observed
    }

    init(_ host: String, _ fingerprint: String) {
        self.host = host
        self.fingerprint = fingerprint
        super.init()
    }

    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest,
                    completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }

    func urlSession(_ session: URLSession, didReceive challenge: URLAuthenticationChallenge,
                    completionHandler: @escaping (URLSession.AuthChallengeDisposition, URLCredential?) -> Void) {
        let space = challenge.protectionSpace
        guard space.authenticationMethod == NSURLAuthenticationMethodServerTrust,
              space.host.lowercased() == host.lowercased(), space.port == 9523,
              let trust = space.serverTrust,
              let chain = SecTrustCopyCertificateChain(trust) as? [SecCertificate],
              let leaf = chain.first else {
            completionHandler(.cancelAuthenticationChallenge, nil)
            return
        }
        let hash = SHA256.hash(data: SecCertificateCopyData(leaf) as Data)
            .map { String(format: "%02X", $0) }.joined()
        lock.lock()
        observed = hash
        lock.unlock()
        if hash == fingerprint {
            completionHandler(.useCredential, URLCredential(trust: trust))
        } else {
            completionHandler(.cancelAuthenticationChallenge, nil)
        }
    }
}

struct InputCipher {
    private var counter: UInt64 = 0
    private var key: SymmetricKey?
    mutating func reset(_ token: String) {
        let tag = HMAC<SHA256>.authenticationCode(for: Data("BloodyRemote UDP v1".utf8),
                                                 using: SymmetricKey(data: Data(token.utf8)))
        key = SymmetricKey(data: Data(tag))
    }

    mutating func packet(_ kind: Character, _ a: Int, _ b: Int) throws -> Data? {
        guard let key, let byte = kind.asciiValue else { return nil }
        counter = max(counter + 1, UInt64(Date().timeIntervalSince1970 * 1_000_000_000))
        var nonce = Data()
        withUnsafeBytes(of: UInt32.random(in: .min ... .max)) { nonce.append(contentsOf: $0) }
        withUnsafeBytes(of: counter.bigEndian) { nonce.append(contentsOf: $0) }
        var body = Data([byte])
        for value in [a, b] {
            withUnsafeBytes(of: Int32(clamping: value).bigEndian) { body.append(contentsOf: $0) }
        }
        return try AES.GCM.seal(body, using: key, nonce: AES.GCM.Nonce(data: nonce)).combined
    }
}
