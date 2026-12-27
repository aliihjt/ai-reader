#if DEBUG
import UIKit
import WebKit

/// Only in test builds: tools/ios/run.py starts the app in the simulator with a script to run in the page,
/// and reads what happened from Documents/test.txt.
enum SelfTest {
    private static var done = false

    static func note(_ name: String, _ text: String) {
        let file = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("test.txt")
        let old = (try? String(contentsOf: file, encoding: .utf8)) ?? ""
        try? (old + "\(name): \(text)\n").write(to: file, atomically: true, encoding: .utf8)
    }

    static func run(in web: WKWebView) {
        guard !done, let path = ProcessInfo.processInfo.environment["AIREADER_SCRIPT"],
              let script = try? String(contentsOfFile: path, encoding: .utf8) else { return }
        done = true
        web.callAsyncJavaScript(script, arguments: [:], in: nil, in: .page) { result in
            if case .failure(let error) = result { note("script", "FAIL \(error)") }
            note("done", "clipboard \(UIPasteboard.general.hasStrings)")
        }
    }
}
#endif
