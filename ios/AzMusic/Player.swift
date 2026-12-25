import AVFoundation
import MediaPlayer

@MainActor final class Player: ObservableObject {
    @Published var current: Track?
    @Published var playing = false
    @Published var position = 0.0
    @Published var duration = 0.0
    @Published var shuffle = false
    @Published var repeatAll = false
    @Published var queue: [Track] = []
    @Published var error = ""
    private var engine: AVPlayer?
    private var observer: Any?
    private var endObserver: NSObjectProtocol?
    private let library: Library
    private let replay: Replay
    private let activation: Activation
    init(library: Library, activation: Activation, replay: Replay) {
        self.library = library; self.activation = activation; self.replay = replay
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .default)
        try? AVAudioSession.sharedInstance().setActive(true)
        let center = MPRemoteCommandCenter.shared()
        center.playCommand.addTarget { [weak self] _ in Task { @MainActor in self?.resume() }; return .success }
        center.pauseCommand.addTarget { [weak self] _ in Task { @MainActor in self?.pause() }; return .success }
        center.nextTrackCommand.addTarget { [weak self] _ in Task { @MainActor in self?.next() }; return .success }
        center.previousTrackCommand.addTarget { [weak self] _ in Task { @MainActor in self?.previous() }; return .success }
        center.changePlaybackPositionCommand.addTarget { [weak self] event in if let event = event as? MPChangePlaybackPositionCommandEvent { Task { @MainActor in self?.seek(event.positionTime) } }; return .success }
    }
    func play(_ track: Track, from list: [Track]? = nil) {
        if track.source == .online && !activation.active { error = "Activate online access in Settings."; return }
        if let list { queue = list }
        let url: URL
        if track.source == .online { guard let remote = URL(string: track.file), remote.scheme == "https" else { error = "Invalid audio URL"; return }; url = remote }
        else { url = URL.documentsDirectory.appending(path: track.file); guard FileManager.default.fileExists(atPath: url.path) else { error = "Audio file is missing"; return } }
        if let observer, let engine { engine.removeTimeObserver(observer) }
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
        recordListening(); engine?.pause(); engine = AVPlayer(url: url); current = track; position = 0; duration = 0
        observer = engine?.addPeriodicTimeObserver(forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main) { [weak self] time in Task { @MainActor in guard let self else { return }; self.position = time.seconds.isFinite ? time.seconds : 0; let seconds = self.engine?.currentItem?.duration.seconds ?? 0; self.duration = seconds.isFinite ? seconds : 0; self.updateNowPlaying() } }
        endObserver = NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: engine?.currentItem, queue: .main) { [weak self] _ in Task { @MainActor in self?.next() } }
        engine?.play(); playing = true; library.record(track.id); updateNowPlaying()
    }
    func pause() { recordListening(); engine?.pause(); playing = false; updateNowPlaying() }
    func resume() { if current?.source == .online && !activation.active { pause(); error = "Online access expired."; return }; engine?.play(); playing = true; updateNowPlaying() }
    func toggle() { playing ? pause() : resume() }
    func seek(_ seconds: Double) { engine?.seek(to: CMTime(seconds: max(0, seconds), preferredTimescale: 600)) }
    func next() { guard let current else { return }; if shuffle, let candidate = queue.filter({ $0.id != current.id }).randomElement() { play(candidate); return }; guard let index = queue.firstIndex(of: current) else { pause(); return }; let nextIndex = index + 1; if nextIndex < queue.count { play(queue[nextIndex]) } else if repeatAll, let first = queue.first { play(first) } else { pause() } }
    func previous() { guard let current, let index = queue.firstIndex(of: current) else { return }; if position > 3 { seek(0) } else if index > 0 { play(queue[index - 1]) } else { seek(0) } }
    func enqueue(_ track: Track) { queue.append(track) }
    func moveQueue(from: IndexSet, to: Int) { queue.move(fromOffsets: from, toOffset: to) }
    private var lastRecorded = 0.0
    private func recordListening() { if let current, position > lastRecorded { replay.record(current.id, seconds: position - lastRecorded) }; lastRecorded = position }
    private func updateNowPlaying() { guard let current else { return }; MPNowPlayingInfoCenter.default().nowPlayingInfo = [MPMediaItemPropertyTitle: current.title, MPMediaItemPropertyArtist: current.artist, MPMediaItemPropertyPlaybackDuration: duration, MPNowPlayingInfoPropertyElapsedPlaybackTime: position, MPNowPlayingInfoPropertyPlaybackRate: playing ? 1 : 0] }
}
