import Foundation
import SwiftUI

private struct AdminSession: Decodable { let token: String; let expiresAt: Int64 }
private struct AdminList: Decodable { let requests: [AdminRequest] }
struct AdminRequest: Decodable, Identifiable { let id: Int64; let email: String; let status: String; let durationDays: Int? }
private struct AdminCredentials: Encodable { let email: String; let password: String }
private struct Decision: Encodable { let durationDays: Int?; let lifetime: Bool }
@MainActor final class AdminAccess: ObservableObject {
    @Published private(set) var requests: [AdminRequest] = []
    @Published private(set) var authenticated = false
    @Published var message = ""
    private var token: String?
    private var expiresAt: Int64 = 0
    private let base = URL(string: "https://activation-api.azeemzahira111.workers.dev/")!
    func login(email: String, password: String) async {
        defer { message = "" }
        do {
            var request = URLRequest(url: base.appending(path: "admin/login"))
            request.httpMethod = "POST"
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = try JSONEncoder().encode(AdminCredentials(email: email.trimmingCharacters(in: .whitespacesAndNewlines), password: password))
            let (bytes, response) = try await URLSession.shared.data(for: request)
            guard (response as? HTTPURLResponse)?.statusCode == 200 else { message = "Admin login failed."; return }
            let session = try JSONDecoder().decode(AdminSession.self, from: bytes)
            token = session.token
            expiresAt = session.expiresAt
            authenticated = true
            await refresh()
        } catch { message = error.localizedDescription }
    }
    func logout() { token = nil; expiresAt = 0; authenticated = false; requests = [] }
    private func authorizedRequest(_ path: String, method: String = "GET", body: Data? = nil) -> URLRequest? {
        guard let token, expiresAt > Int64(Date().timeIntervalSince1970 * 1000) else { logout(); message = "Admin session expired."; return nil }
        var request = URLRequest(url: base.appending(path: path))
        request.httpMethod = method
        request.setValue("Bearer " + token, forHTTPHeaderField: "Authorization")
        if let body { request.setValue("application/json", forHTTPHeaderField: "Content-Type"); request.httpBody = body }
        return request
    }
    func refresh() async {
        guard let request = authorizedRequest("admin/requests") else { return }
        do { let (bytes, response) = try await URLSession.shared.data(for: request); guard let status = (response as? HTTPURLResponse)?.statusCode else { return }; if status == 401 { logout(); message = "Admin session expired."; return }; guard status == 200 else { message = "Could not load requests."; return }; requests = try JSONDecoder().decode(AdminList.self, from: bytes).requests } catch { message = error.localizedDescription }
    }
    func decide(id: Int64, action: String, days: Int? = nil) async {
        guard ["approve", "reject", "revoke", "reset-device"].contains(action) else { return }
        let body = try? JSONEncoder().encode(Decision(durationDays: days, lifetime: action == "approve" && days == nil))
        guard let request = authorizedRequest("admin/requests/\(id)/\(action)", method: "POST", body: body) else { return }
        do { let (_, response) = try await URLSession.shared.data(for: request); guard let status = (response as? HTTPURLResponse)?.statusCode else { return }; if status == 401 { logout(); message = "Admin session expired."; return }; guard status == 200 else { message = "Admin action failed."; return }; await refresh() } catch { message = error.localizedDescription }
    }
}
struct AdminView: View {
    @StateObject private var admin = AdminAccess()
    @State private var email = ""
    @State private var password = ""
    @State private var pending: (Int64, String, Int?)?
    var body: some View { NavigationStack { Form {
        if !admin.authenticated { Section("Administrator sign in") { TextField("Admin email", text: $email).textInputAutocapitalization(.never); SecureField("Activation server password", text: $password); Button("Sign in") { Task { await admin.login(email: email, password: password); password = "" } } } }
        else { Section { Button("Refresh") { Task { await admin.refresh() } }; Button("Sign out") { admin.logout() } }; Section("Requests") { ForEach(admin.requests) { item in VStack(alignment: .leading) { Text(item.email); Text(item.status).font(.caption); Menu("Manage") { Button("Approve 30 days") { pending = (item.id, "approve", 30) }; Button("Approve 60 days") { pending = (item.id, "approve", 60) }; Button("Approve 90 days") { pending = (item.id, "approve", 90) }; Button("Approve lifetime") { pending = (item.id, "approve", nil) }; Button("Reject") { pending = (item.id, "reject", nil) }; Button("Revoke") { pending = (item.id, "revoke", nil) }; Button("Reset device") { pending = (item.id, "reset-device", nil) } } } } } }
        if !admin.message.isEmpty { Text(admin.message).foregroundStyle(.red) }
    }.navigationTitle("Admin access").confirmationDialog("Confirm admin action", isPresented: Binding(get: { pending != nil }, set: { if !$0 { pending = nil } })) { Button("Confirm") { if let choice = pending { Task { await admin.decide(id: choice.0, action: choice.1, days: choice.2) } }; pending = nil }; Button("Cancel", role: .cancel) { pending = nil } } } }
}
