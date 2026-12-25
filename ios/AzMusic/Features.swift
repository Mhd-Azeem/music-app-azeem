import Foundation
import AVFoundation

struct ListeningEntry: Codable { let trackID: UUID; let date: Date; let seconds: Double }
struct ReplaySummary { let plays: Int; let seconds: Double; let topTracks: [(UUID, Double)] }
@MainActor final class Replay: ObservableObject {
    @Published private(set) var entries: [ListeningEntry] = []
    private var file: URL { URL.documentsDirectory.appending(path: "replay.json") }
    init() { if let data = try? Data(contentsOf: file), let saved = try? JSONDecoder().decode([ListeningEntry].self, from: data) { entries = saved } }
    func record(_ track: UUID, seconds: Double) { guard seconds >= 1 else { return }; entries.append(ListeningEntry(trackID: track, date: Date(), seconds: seconds)); if let data = try? JSONEncoder().encode(entries) { try? data.write(to: file, options: .atomic) } }
    func summary(since date: Date = .distantPast) -> ReplaySummary { let relevant = entries.filter { $0.date >= date }; let totals = Dictionary(grouping: relevant, by: \.trackID).mapValues { $0.reduce(0) { $0 + $1.seconds } }; return ReplaySummary(plays: relevant.count, seconds: relevant.reduce(0) { $0 + $1.seconds }, topTracks: totals.sorted { $0.value > $1.value }.map { ($0.key, $0.value) }) }
}
struct Transfer: Identifiable, Codable {
    let id: UUID
    let title: String
    let url: URL
    var fraction: Double?
    var state: State
    enum State: String, Codable { case pending, downloading, completed, failed }
}
@MainActor final class Downloads: NSObject, ObservableObject, URLSessionDownloadDelegate {
    @Published private(set) var transfers: [UUID: Transfer] = [:] { didSet { save() } }
    var onComplete: ((UUID, URL) -> Void)?
    private var tasks: [Int: UUID] = [:]
    private lazy var session = URLSession(configuration: .default, delegate: self, delegateQueue: nil)
    private var file: URL { URL.documentsDirectory.appending(path: "transfers.json") }
    override init() {
        super.init()
        if let bytes = try? Data(contentsOf: file), let saved = try? JSONDecoder().decode([UUID: Transfer].self, from: bytes) {
            transfers = saved.mapValues { transfer in
                var copy = transfer
                if copy.state == .downloading || copy.state == .pending { copy.state = .failed; copy.fraction = nil }
                return copy
            }
        }
    }
    private func save() { if let bytes = try? JSONEncoder().encode(transfers) { try? bytes.write(to: file, options: .atomic) } }
    func start(id: UUID = UUID(), title: String, address: String) -> UUID? {
        guard let url = URL(string: address), url.scheme == "https", url.host != nil else { return nil }
        transfers[id] = Transfer(id: id, title: title, url: url, fraction: nil, state: .pending)
        launch(id)
        return id
    }
    func retry(_ id: UUID) { guard transfers[id]?.state == .failed else { return }; launch(id) }
    private func launch(_ id: UUID) {
        guard let transfer = transfers[id] else { return }
        transfers[id]?.state = .downloading
        transfers[id]?.fraction = nil
        let task = session.downloadTask(with: transfer.url)
        tasks[task.taskIdentifier] = id
        task.resume()
    }
    nonisolated func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didWriteData bytesWritten: Int64, totalBytesWritten: Int64, totalBytesExpectedToWrite: Int64) {
        Task { @MainActor in
            guard let id = tasks[downloadTask.taskIdentifier] else { return }
            transfers[id]?.fraction = totalBytesExpectedToWrite > 0 ? Double(totalBytesWritten) / Double(totalBytesExpectedToWrite) : nil
        }
    }
    nonisolated func urlSession(_ session: URLSession, downloadTask: URLSessionDownloadTask, didFinishDownloadingTo location: URL) {
        let status = (downloadTask.response as? HTTPURLResponse)?.statusCode
        let taskID = downloadTask.taskIdentifier
        Task { @MainActor in
            guard let id = tasks.removeValue(forKey: taskID), let transfer = transfers[id] else { return }
            guard status == 200 || status == 206 else { transfers[id]?.state = .failed; return }
            let ext = transfer.url.pathExtension.isEmpty ? "audio" : transfer.url.pathExtension
            let target = URL.documentsDirectory.appending(path: id.uuidString + "." + ext)
            do {
                try FileManager.default.moveItem(at: location, to: target)
                transfers[id]?.fraction = 1
                transfers[id]?.state = .completed
                onComplete?(id, target)
            } catch { transfers[id]?.state = .failed }
        }
    }
    nonisolated func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        guard error != nil else { return }
        Task { @MainActor in
            guard let id = tasks.removeValue(forKey: task.taskIdentifier) else { return }
            transfers[id]?.state = .failed
        }
    }
}
