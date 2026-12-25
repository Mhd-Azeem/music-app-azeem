import Foundation

enum TrackSource: String, Codable { case local, downloaded, online }
struct Track: Identifiable, Codable, Hashable {
    var id: UUID = UUID()
    var title: String
    var artist: String
    var file: String
    var source: TrackSource = .local
}
struct Playlist: Identifiable, Codable {
    var id: UUID = UUID()
    var name: String
    var tracks: [UUID] = []
}
struct LibraryData: Codable {
    var tracks: [Track] = []
    var favorites: Set<UUID> = []
    var recents: [UUID] = []
    var playlists: [Playlist] = []
    var lyrics: [UUID: String] = [:]
}
@MainActor final class Library: ObservableObject {
    @Published var data = LibraryData() { didSet { save() } }
    private var fileURL: URL { URL.documentsDirectory.appending(path: "library.json") }
    init() { if let bytes = try? Data(contentsOf: fileURL), let value = try? JSONDecoder().decode(LibraryData.self, from: bytes) { data = value } }
    func save() { if let bytes = try? JSONEncoder().encode(data) { try? bytes.write(to: fileURL, options: .atomic) } }
    func importFiles(_ urls: [URL]) {
        for url in urls {
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            let id = UUID(), ext = url.pathExtension
            let name = id.uuidString + (ext.isEmpty ? "" : "." + ext)
            let target = URL.documentsDirectory.appending(path: name)
            guard (try? FileManager.default.copyItem(at: url, to: target)) != nil else { continue }
            data.tracks.append(Track(id: id, title: url.deletingPathExtension().lastPathComponent, artist: "Local file", file: name))
        }
    }
    func addDownloaded(id: UUID, title: String, file: URL) { data.tracks.append(Track(id: id, title: title, artist: "Downloaded file", file: file.lastPathComponent, source: .downloaded)) }
    func setLyrics(_ text: String, for id: UUID) { data.lyrics[id] = text }
    func toggleFavorite(_ id: UUID) { if data.favorites.contains(id) { data.favorites.remove(id) } else { data.favorites.insert(id) } }
    func record(_ id: UUID) { data.recents.removeAll { $0 == id }; data.recents.insert(id, at: 0); data.recents = Array(data.recents.prefix(100)) }
    func createPlaylist(_ name: String) { let value = name.trimmingCharacters(in: .whitespacesAndNewlines); if !value.isEmpty { data.playlists.append(Playlist(name: value)) } }
    func add(_ track: UUID, to playlist: UUID) { guard let index = data.playlists.firstIndex(where: { $0.id == playlist }) else { return }; if !data.playlists[index].tracks.contains(track) { data.playlists[index].tracks.append(track) } }
    func remove(_ track: Track) { data.tracks.removeAll { $0.id == track.id }; data.favorites.remove(track.id); data.recents.removeAll { $0 == track.id }; for index in data.playlists.indices { data.playlists[index].tracks.removeAll { $0 == track.id } }; if track.source != .online { try? FileManager.default.removeItem(at: URL.documentsDirectory.appending(path: track.file)) } }
}
