import Foundation

struct CatalogSong: Decodable, Identifiable { let id: String; let title: String; let artist: String; let audioURL: URL
    enum CodingKeys: String, CodingKey { case id, title, artist, audioURL = "audioUrl" }
}
@MainActor final class AuthorizedSources: ObservableObject {
    @Published var catalogURL = UserDefaults.standard.string(forKey: "catalogURL") ?? ""
    @Published var songs: [CatalogSong] = []
    @Published var error = ""
    func search(_ term: String) async {
        guard let base = URL(string: catalogURL), base.scheme == "https", base.host != nil else { error = "Set an authorized HTTPS catalog endpoint."; return }
        var components = URLComponents(url: base, resolvingAgainstBaseURL: false)!
        components.queryItems = (components.queryItems ?? []) + [URLQueryItem(name: "q", value: term)]
        do { let (data, response) = try await URLSession.shared.data(from: components.url!); guard (response as? HTTPURLResponse)?.statusCode == 200 else { error = "Catalog request failed."; return }; songs = try JSONDecoder().decode([CatalogSong].self, from: data); error = "" } catch { self.error = error.localizedDescription }
    }
    func saveEndpoint() { UserDefaults.standard.set(catalogURL, forKey: "catalogURL") }
}
