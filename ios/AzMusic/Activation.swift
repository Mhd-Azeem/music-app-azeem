import Foundation
import Security

struct ActivationRecord: Codable { var email = ""; var status = "NOT_ACTIVATED"; var expirationDate: Int64? }
private struct ActivationResponse: Decodable { let activation: ActivationRecord; let serverTimestamp: Int64 }
private struct RequestBody: Encodable { let email: String; let deviceId: String }
@MainActor final class Activation: ObservableObject {
    @Published private(set) var record = ActivationRecord()
    @Published var error = ""
    private let base = URL(string: "https://activation-api.azeemzahira111.workers.dev/")!
    private let defaults = UserDefaults.standard
    private var deviceId: String {
        if let bytes = Self.readKeychain("deviceId"), let id = String(data: bytes, encoding: .utf8) { return id }
        let id = UUID().uuidString
        Self.writeKeychain("deviceId", Data(id.utf8))
        return id
    }
    init() { if let bytes = Self.readKeychain("activation"), let value = try? JSONDecoder().decode(ActivationRecord.self, from: bytes) { record = value } }
    var active: Bool {
        guard record.status == "ACTIVE", let verified = defaults.object(forKey: "verifiedAt") as? Double else { return false }
        let now = Date().timeIntervalSince1970 * 1000
        return now + 300_000 >= verified && now - verified <= 604_800_000 && (record.expirationDate == nil || record.expirationDate! > Int64(now))
    }
    func request(_ email: String) async { await fetch(email, path: "activation/request", method: "POST") }
    func login(_ email: String) async { await fetch(email, path: "activation/status", method: "GET") }
    func refresh() async { if !record.email.isEmpty { await login(record.email) } }
    func logout() { record = ActivationRecord(); defaults.removeObject(forKey: "verifiedAt"); Self.deleteKeychain("activation") }
    private func fetch(_ email: String, path: String, method: String) async {
        let address = email.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard address.contains("@"), address.contains(".") else { error = "Enter a valid email address."; return }
        var components = URLComponents(url: base.appending(path: path), resolvingAgainstBaseURL: false)!
        if method == "GET" { components.queryItems = [URLQueryItem(name: "email", value: address), URLQueryItem(name: "deviceId", value: deviceId)] }
        var request = URLRequest(url: components.url!)
        request.httpMethod = method
        if method == "POST" { request.setValue("application/json", forHTTPHeaderField: "Content-Type"); request.httpBody = try? JSONEncoder().encode(RequestBody(email: address, deviceId: deviceId)) }
        do {
            let (bytes, response) = try await URLSession.shared.data(for: request)
            guard (response as? HTTPURLResponse)?.statusCode == 200 else { error = "Activation server rejected the request."; return }
            let value = try JSONDecoder().decode(ActivationResponse.self, from: bytes)
            record = value.activation
            Self.writeKeychain("activation", try JSONEncoder().encode(record))
            defaults.set(Date().timeIntervalSince1970 * 1000, forKey: "verifiedAt")
            error = ""
        } catch { self.error = error.localizedDescription }
    }
    private static func readKeychain(_ key: String) -> Data? { var value: CFTypeRef?; guard SecItemCopyMatching([kSecClass: kSecClassGenericPassword, kSecAttrService: "AzMusic", kSecAttrAccount: key, kSecReturnData: true, kSecMatchLimit: kSecMatchLimitOne] as CFDictionary, &value) == errSecSuccess else { return nil }; return value as? Data }
    private static func writeKeychain(_ key: String, _ data: Data) { deleteKeychain(key); SecItemAdd([kSecClass: kSecClassGenericPassword, kSecAttrService: "AzMusic", kSecAttrAccount: key, kSecValueData: data] as CFDictionary, nil) }
    private static func deleteKeychain(_ key: String) { SecItemDelete([kSecClass: kSecClassGenericPassword, kSecAttrService: "AzMusic", kSecAttrAccount: key] as CFDictionary) }
}
