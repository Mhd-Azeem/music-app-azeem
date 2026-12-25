import XCTest
@testable import AzMusic

@MainActor final class AzMusicTests: XCTestCase {
    func testReplayTotals() { let replay = Replay(); let id = UUID(); let before = replay.summary(); replay.record(id, seconds: 12); replay.record(id, seconds: 18); let after = replay.summary(); XCTAssertEqual(after.plays - before.plays, 2); XCTAssertEqual(after.seconds - before.seconds, 30); XCTAssertEqual(after.topTracks.first?.0, id) }
    func testLibraryFavoritesAndPlaylistsPersist() { let library = Library(); let id = UUID(); library.data.tracks.append(Track(id: id, title: "Silent fixture", artist: "Test", file: "silent.wav")); library.toggleFavorite(id); library.createPlaylist("Tests"); let playlist = library.data.playlists.last!.id; library.add(id, to: playlist); let restored = Library(); XCTAssertTrue(restored.data.favorites.contains(id)); XCTAssertTrue(restored.data.playlists.first(where: { $0.id == playlist })?.tracks.contains(id) == true); library.remove(library.data.tracks.first { $0.id == id }!) }
    func testDownloadRejectsNonHTTPS() { let downloads = Downloads(); XCTAssertNil(downloads.start(title: "Invalid", address: "http://example.invalid/file.mp3")); XCTAssertTrue(downloads.transfers.isEmpty) }
    func testActivationStartsWithoutAccessAfterLogout() { let activation = Activation(); activation.logout(); XCTAssertFalse(activation.active); XCTAssertEqual(activation.record.status, "NOT_ACTIVATED") }
}
