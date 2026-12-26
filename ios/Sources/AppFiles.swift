import Foundation
import WebKit

/// Serves the web app from inside the app (aireader://app/…), and fetches free books, poems and web
/// articles for it: the same two helpers, /net and /page, that web/serve.py has on a laptop.
final class AppFiles: NSObject, WKURLSchemeHandler, URLSessionTaskDelegate {
    static let scheme = "aireader"
    static let start = URL(string: "aireader://app/index.html")!
    private static let hosts: Set<String> = ["gutendex.com", "www.gutenberg.org", "gutenberg.org", "api.ganjoor.net"]
    private static let types = ["html": "text/html; charset=utf-8", "js": "text/javascript; charset=utf-8", "mjs": "text/javascript; charset=utf-8",
                                "webmanifest": "application/manifest+json", "png": "image/png", "ttf": "font/ttf",
                                "pfb": "application/octet-stream", "bcmap": "application/octet-stream"]
    private let root = Bundle.main.bundleURL.appendingPathComponent("web").standardizedFileURL
    private var running: [ObjectIdentifier: URLSessionDataTask] = [:]
    private lazy var session = URLSession(configuration: .ephemeral, delegate: self, delegateQueue: .main)

    func webView(_ webView: WKWebView, start task: WKURLSchemeTask) {
        guard let url = task.request.url, let parts = URLComponents(url: url, resolvingAgainstBaseURL: false), url.host == "app" else {
            return reply(task, 404, "text/plain", Data())
        }
        let address = parts.queryItems?.first { $0.name == "u" }?.value
        switch parts.path {
        case "/net": fetch(task, address, page: false)
        case "/page": fetch(task, address, page: true)
        default:
            let file = root.appendingPathComponent(parts.path).standardizedFileURL
            guard file.path.hasPrefix(root.path + "/"), let type = Self.types[file.pathExtension], let data = try? Data(contentsOf: file) else {
                return reply(task, 404, "text/plain", Data())
            }
            reply(task, 200, type, data)
        }
    }

    func webView(_ webView: WKWebView, stop task: WKURLSchemeTask) {
        running.removeValue(forKey: ObjectIdentifier(task))?.cancel()
    }

    private func reply(_ task: WKURLSchemeTask, _ status: Int, _ type: String, _ data: Data, _ extra: [String: String] = [:]) {
        var headers = ["Content-Type": type, "Content-Length": String(data.count), "Cache-Control": "no-store"]
        headers.merge(extra) { $1 }
        task.didReceive(HTTPURLResponse(url: task.request.url!, statusCode: status, httpVersion: "HTTP/1.1", headerFields: headers)!)
        task.didReceive(data)
        task.didFinish()
    }

    private func fail(_ task: WKURLSchemeTask, _ status: Int, _ why: String) {
        let body = (try? JSONSerialization.data(withJSONObject: ["error": String(why.prefix(200))])) ?? Data()
        reply(task, status, "application/json", body)
    }

    /// Books and poems: only the four sites. Articles: any public website, never something on the home network.
    private static func allowed(_ url: URL, page: Bool) -> Bool {
        guard url.scheme == "https", let host = url.host?.lowercased(), url.user == nil, url.port == nil || url.port == 443 else { return false }
        if !page { return hosts.contains(host) }
        let number = host.contains(":") || host.allSatisfy { $0.isNumber || $0 == "." }
        return !number && host.contains(".") && ![".local", ".lan", ".home", ".internal", ".localhost", ".home.arpa"].contains { host.hasSuffix($0) }
    }

    private func fetch(_ task: WKURLSchemeTask, _ address: String?, page: Bool) {
        var text = address ?? ""
        if page, text.lowercased().hasPrefix("http://") { text = "https://" + text.dropFirst(7) }
        guard let url = URL(string: text), Self.allowed(url, page: page) else { return fail(task, 403, "not allowed") }
        var request = URLRequest(url: url, timeoutInterval: 40)
        request.setValue(page ? "Mozilla/5.0 (iPhone) AIReader" : "AIReader", forHTTPHeaderField: "User-Agent")
        let id = ObjectIdentifier(task)
        let job = session.dataTask(with: request) { [weak self] data, response, error in
            guard let self = self, self.running.removeValue(forKey: id) != nil else { return }  // the page stopped waiting
            guard let data = data, let r = response as? HTTPURLResponse else { return self.fail(task, 502, error?.localizedDescription ?? "offline") }
            guard (200..<300).contains(r.statusCode) else { return self.fail(task, 502, String(r.statusCode)) }
            guard data.count <= (page ? 5 : 60) << 20 else { return self.fail(task, 413, "too big") }
            let type = r.value(forHTTPHeaderField: "Content-Type") ?? "application/octet-stream"
            if !page { return self.reply(task, 200, type, data) }
            guard ["text/html", "application/xhtml+xml", "text/plain"].contains(where: { type.lowercased().hasPrefix($0) }) else {
                return self.fail(task, 415, "not a web page")
            }
            // handed over as bytes, so a web page never runs as part of the app
            self.reply(task, 200, "application/octet-stream", data, ["X-Page-Type": type])
        }
        job.taskDescription = page ? "page" : "net"
        running[id] = job
        job.resume()
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        let page = task.taskDescription == "page"
        completionHandler(request.url.map { Self.allowed($0, page: page) } == true ? request : nil)
    }
}
