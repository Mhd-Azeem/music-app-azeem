import SwiftUI
import UniformTypeIdentifiers

@main struct AzMusicApp: App {
    @StateObject private var library: Library
    @StateObject private var activation: Activation
    @StateObject private var player: Player
    @StateObject private var replay: Replay
    @StateObject private var downloads: Downloads
    @StateObject private var sources = AuthorizedSources()
    init() { let library = Library(), activation = Activation(), replay = Replay(), downloads = Downloads(); downloads.onComplete = { id, file in library.addDownloaded(id: id, title: downloads.transfers[id]?.title ?? "Download", file: file) }; _replay = StateObject(wrappedValue: replay); _downloads = StateObject(wrappedValue: downloads); _library = StateObject(wrappedValue: library); _activation = StateObject(wrappedValue: activation); _player = StateObject(wrappedValue: Player(library: library, activation: activation, replay: replay)) }
    var body: some Scene { WindowGroup { MainView().environmentObject(library).environmentObject(activation).environmentObject(player).environmentObject(replay).environmentObject(downloads).environmentObject(sources) } }
}
private enum Tab: String, CaseIterable { case home = "Home", search = "Search", library = "Library"; var icon: String { switch self { case .home: "house.fill"; case .search: "magnifyingglass"; case .library: "square.stack.fill" } } }
struct MainView: View {
    @EnvironmentObject private var library: Library
    @EnvironmentObject private var player: Player
    @State private var tab = Tab.home
    @State private var showPlayer = false
    @State private var showSettings = false
    @State private var importing = false
    @State private var query = ""
    @State private var playlistName = ""
    @State private var showCreate = false
    @State private var showExtras = false
    var body: some View {
        NavigationStack {
            ZStack { Color(red: 0.055, green: 0.065, blue: 0.09).ignoresSafeArea(); VStack(spacing: 0) {
                ScrollView { VStack(alignment: .leading, spacing: 20) {
                    if tab == .home { home }
                    if tab == .search { search }
                    if tab == .library { libraryView }
                }.padding(20) }.frame(maxWidth: .infinity, maxHeight: .infinity)
                if player.current != nil { miniPlayer }
                HStack(spacing: 34) { ForEach(Tab.allCases, id: \.self) { item in Button { tab = item } label: { Label(item.rawValue, systemImage: item.icon).labelStyle(.titleAndIcon).font(.caption).foregroundStyle(tab == item ? .white : .gray) } } }.padding(.horizontal, 24).padding(.vertical, 14).background(.white.opacity(0.11), in: Capsule()).padding(.bottom, 8)
            } }.toolbar { ToolbarItem(placement: .topBarLeading) { Text("AzMusic").font(.title2.bold()).foregroundStyle(.white) }; ToolbarItem(placement: .topBarTrailing) { Button { showExtras = true } label: { Image(systemName: "waveform").foregroundStyle(.white) }; Button { showSettings = true } label: { Image(systemName: "gearshape").foregroundStyle(.white) } } }.toolbarBackground(.hidden).preferredColorScheme(.dark)
            .fileImporter(isPresented: $importing, allowedContentTypes: [.audio, .mp3, .mpeg4Audio], allowsMultipleSelection: true) { result in if case .success(let urls) = result { library.importFiles(urls) } }
            .sheet(isPresented: $showPlayer) { NowPlayingView() }
            .sheet(isPresented: $showSettings) { SettingsView() }
            .sheet(isPresented: $showExtras) { ExtrasView() }
            .alert("New playlist", isPresented: $showCreate) { TextField("Name", text: $playlistName); Button("Create") { library.createPlaylist(playlistName); playlistName = "" }; Button("Cancel", role: .cancel) {} }
            .alert("Playback", isPresented: Binding(get: { !player.error.isEmpty }, set: { if !$0 { player.error = "" } })) { Button("OK") { player.error = "" } } message: { Text(player.error) }
        }
    }
    private var home: some View { VStack(alignment: .leading, spacing: 18) { Text("Your music").font(.largeTitle.bold()); Button { importing = true } label: { Label("Import audio files", systemImage: "square.and.arrow.down").frame(maxWidth: .infinity).padding().background(.purple.opacity(0.35), in: RoundedRectangle(cornerRadius: 16)) }; section("Recently played", tracks: library.data.recents.compactMap { id in library.data.tracks.first { $0.id == id } }); section("All songs", tracks: library.data.tracks) } }
    private var search: some View { VStack(alignment: .leading) { TextField("Search your music", text: $query).textFieldStyle(.roundedBorder); section("Songs", tracks: library.data.tracks.filter { query.isEmpty || $0.title.localizedCaseInsensitiveContains(query) || $0.artist.localizedCaseInsensitiveContains(query) }) } }
    private var libraryView: some View { VStack(alignment: .leading, spacing: 18) { HStack { Text("Library").font(.largeTitle.bold()); Spacer(); Button { importing = true } label: { Image(systemName: "plus") } }; section("Favorites", tracks: library.data.tracks.filter { library.data.favorites.contains($0.id) }); HStack { Text("Playlists").font(.title2.bold()); Spacer(); Button { showCreate = true } label: { Image(systemName: "plus.circle") } }; ForEach(library.data.playlists) { playlist in NavigationLink { PlaylistView(id: playlist.id) } label: { Label(playlist.name, systemImage: "music.note.list").padding().frame(maxWidth: .infinity, alignment: .leading).background(.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12)) } }; section("All songs", tracks: library.data.tracks) } }
    private func section(_ title: String, tracks: [Track]) -> some View { VStack(alignment: .leading, spacing: 10) { Text(title).font(.title2.bold()); if tracks.isEmpty { Text("No songs yet").foregroundStyle(.secondary) }; ForEach(tracks) { track in TrackRow(track: track, list: tracks) } } }
    private var miniPlayer: some View { HStack(spacing: 12) { Image(systemName: "music.note").frame(width: 42, height: 42).background(.purple.opacity(0.4), in: RoundedRectangle(cornerRadius: 6)); Button { showPlayer = true } label: { VStack(alignment: .leading) { Text(player.current?.title ?? "").lineLimit(1).font(.subheadline.bold()); Text(player.current?.artist ?? "").lineLimit(1).font(.caption).foregroundStyle(.secondary) }.frame(maxWidth: .infinity, alignment: .leading) }; Button { player.toggle() } label: { Image(systemName: player.playing ? "pause.fill" : "play.fill") }; Button { player.next() } label: { Image(systemName: "forward.end.fill") } }.padding(10).background(.white.opacity(0.13), in: RoundedRectangle(cornerRadius: 8)).padding(.horizontal, 12) }
}
struct TrackRow: View {
    @EnvironmentObject private var library: Library
    @EnvironmentObject private var player: Player
    let track: Track
    let list: [Track]
    var body: some View { HStack { Button { player.play(track, from: list) } label: { HStack { Image(systemName: "music.note").frame(width: 38, height: 38).background(.white.opacity(0.1), in: RoundedRectangle(cornerRadius: 8)); VStack(alignment: .leading) { Text(track.title).lineLimit(1); Text(track.artist).font(.caption).foregroundStyle(.secondary) }.frame(maxWidth: .infinity, alignment: .leading) } }; Menu { Button { library.toggleFavorite(track.id) } label: { Label(library.data.favorites.contains(track.id) ? "Remove favorite" : "Favorite", systemImage: "heart") }; Button("Play next") { player.queue.insert(track, at: min(player.queue.count, 1)) }; Button("Add to queue") { player.enqueue(track) }; ForEach(library.data.playlists) { playlist in Button("Add to " + playlist.name) { library.add(track.id, to: playlist.id) } }; Button("Remove from library", role: .destructive) { library.remove(track) } } label: { Image(systemName: "ellipsis").padding(8) } }.padding(9).background(.white.opacity(0.06), in: RoundedRectangle(cornerRadius: 10)) }
}
struct PlaylistView: View { @EnvironmentObject private var library: Library; let id: UUID; var body: some View { let playlist = library.data.playlists.first { $0.id == id }; ScrollView { VStack { ForEach(playlist?.tracks.compactMap { id in library.data.tracks.first { $0.id == id } } ?? []) { track in TrackRow(track: track, list: library.data.tracks) } }.padding() }.navigationTitle(playlist?.name ?? "Playlist") } }
struct NowPlayingView: View {
    @EnvironmentObject private var player: Player
    @EnvironmentObject private var library: Library
    @State private var importingLyrics = false
    var body: some View { NavigationStack { VStack(spacing: 20) { Spacer(); Image(systemName: "music.note").font(.system(size: 100)).frame(maxWidth: .infinity).frame(height: 280).background(.purple.opacity(0.18), in: RoundedRectangle(cornerRadius: 24)); Text(player.current?.title ?? "").font(.title.bold()); Text(player.current?.artist ?? "").foregroundStyle(.secondary); if let track = player.current { Button("Import lyrics text") { importingLyrics = true }; if let lyrics = library.data.lyrics[track.id] { ScrollView { Text(lyrics).frame(maxWidth: .infinity, alignment: .leading) }.frame(maxHeight: 110) } }; Slider(value: Binding(get: { min(player.position, max(player.duration, 1)) }, set: { player.seek($0) }), in: 0...max(player.duration, 1)); HStack { Button { player.shuffle.toggle() } label: { Image(systemName: "shuffle").foregroundStyle(player.shuffle ? .purple : .white) }; Spacer(); Button { player.previous() } label: { Image(systemName: "backward.end.fill") }; Spacer(); Button { player.toggle() } label: { Image(systemName: player.playing ? "pause.circle.fill" : "play.circle.fill").font(.system(size: 58)) }; Spacer(); Button { player.next() } label: { Image(systemName: "forward.end.fill") }; Spacer(); Button { player.repeatAll.toggle() } label: { Image(systemName: "repeat").foregroundStyle(player.repeatAll ? .purple : .white) } }.font(.title2); List { Section("Queue") { ForEach(player.queue) { track in Button(track.title) { player.play(track) } }.onMove(perform: player.moveQueue) } }; Spacer() }.padding().navigationTitle("Now playing").toolbar { EditButton() }.fileImporter(isPresented: $importingLyrics, allowedContentTypes: [.plainText]) { result in if case .success(let url) = result, let track = player.current { let scoped = url.startAccessingSecurityScopedResource(); defer { if scoped { url.stopAccessingSecurityScopedResource() } }; if let text = try? String(contentsOf: url, encoding: .utf8) { library.setLyrics(text, for: track.id) } } } } }
}
struct SettingsView: View { @EnvironmentObject private var activation: Activation; @State private var email = ""; var body: some View { NavigationStack { Form { Section("Online access") { Text(activation.record.status.replacingOccurrences(of: "_", with: " ").capitalized); if !activation.record.email.isEmpty { Text(activation.record.email) }; TextField("Email", text: $email).textContentType(.emailAddress).keyboardType(.emailAddress).textInputAutocapitalization(.never); Button("Request access") { Task { await activation.request(email) } }; Button("Sign in") { Task { await activation.login(email) } }; Button("Refresh status") { Task { await activation.refresh() } }; if !activation.record.email.isEmpty { Button("Sign out") { activation.logout() } }; if !activation.error.isEmpty { Text(activation.error).foregroundStyle(.red) } }; Section("Administration") { NavigationLink("Admin access") { AdminView() } }; Section("About") { Text("AzMusic for iOS"); Text("Import audio files you own or are authorized to use.") } }.navigationTitle("Settings") }.task { await activation.refresh() } } }
struct ExtrasView: View {
    @EnvironmentObject private var library: Library
    @EnvironmentObject private var replay: Replay
    @EnvironmentObject private var downloads: Downloads
    @EnvironmentObject private var player: Player
    @State private var address = ""
    @State private var title = ""
    @State private var message = ""
    @EnvironmentObject private var sources: AuthorizedSources
    @State private var searchTerm = ""
    @State private var radioTitle = ""
    @State private var radioURL = ""
    var body: some View { NavigationStack { Form {
        Section("Replay") { let summary = replay.summary(); Text("Listening sessions: \(summary.plays)"); Text("Minutes listened: \(Int(summary.seconds / 60))"); ForEach(summary.topTracks.prefix(5), id: \.0) { id, seconds in Text("\(library.data.tracks.first(where: { $0.id == id })?.title ?? "Removed song") · \(Int(seconds / 60)) min") } }
        Section("Download your audio") { TextField("Title", text: $title); TextField("Authorized HTTPS audio URL", text: $address).textInputAutocapitalization(.never).keyboardType(.URL); Button("Download") { guard downloads.start(title: title.isEmpty ? "Audio" : title, address: address) != nil else { message = "Enter a valid HTTPS URL."; return }; address = "" }; Text("Only download audio you own or have permission to save.").font(.caption) }
        Section("Transfers") { ForEach(Array(downloads.transfers.values).sorted { $0.title < $1.title }) { transfer in HStack { VStack(alignment: .leading) { Text(transfer.title); switch transfer.state { case .pending, .downloading: if let fraction = transfer.fraction { ProgressView(value: fraction); Text("\(Int(fraction * 100))%").font(.caption) } else { ProgressView() } ; case .completed: Label("Complete", systemImage: "checkmark.circle.fill"); case .failed: Text("Failed").foregroundStyle(.red) } }; Spacer(); if transfer.state == .failed { Button("Retry") { downloads.retry(transfer.id) } } } } }
        Section("Authorized catalog") { TextField("HTTPS search endpoint", text: $sources.catalogURL).textInputAutocapitalization(.never).keyboardType(.URL); Button("Save endpoint") { sources.saveEndpoint() }; TextField("Search", text: $searchTerm); Button("Search catalog") { Task { await sources.search(searchTerm) } }; if !sources.error.isEmpty { Text(sources.error).foregroundStyle(.red) }; ForEach(sources.songs) { song in Button("Play " + song.title + " · " + song.artist) { player.play(Track(title: song.title, artist: song.artist, file: song.audioURL.absoluteString, source: .online)) } } }
        Section("Authorized radio stream") { TextField("Station name", text: $radioTitle); TextField("HTTPS audio URL", text: $radioURL).textInputAutocapitalization(.never).keyboardType(.URL); Button("Play station") { guard let url = URL(string: radioURL), url.scheme == "https" else { message = "Enter a valid HTTPS URL."; return }; player.play(Track(title: radioTitle.isEmpty ? "Radio" : radioTitle, artist: "Your station", file: url.absoluteString, source: .online)) } }
        Section("Queue") { ForEach(player.queue) { track in Text(track.title) } }
    }.navigationTitle("More").alert("Download", isPresented: Binding(get: { !message.isEmpty }, set: { if !$0 { message = "" } })) { Button("OK") { message = "" } } message: { Text(message) } } }
}
