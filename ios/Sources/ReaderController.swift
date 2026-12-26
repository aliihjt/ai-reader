import UIKit
import WebKit

/// One full-screen web view with the reader (web/index.html), plus what a web page can't do by itself in an
/// app: copy, share, save files, ask questions in dialogs and open links in Claude, ChatGPT or Safari.
final class ReaderController: UIViewController, WKNavigationDelegate, WKUIDelegate, WKScriptMessageHandler, WKDownloadDelegate {
    private var web: WKWebView!
    private var saved: [ObjectIdentifier: URL] = [:]

    private static let bridge = """
    window.AIREADER_APP = true;
    (() => {
      const send = m => webkit.messageHandlers.app.postMessage(m);
      const put = (k, v) => Object.defineProperty(navigator, k, {value: v, configurable: true});
      put("clipboard", {writeText: async text => send({copy: String(text)})});
      put("share", async d => send({share: [d.title, d.text, d.url].filter(Boolean).join("\\n\\n")}));
      put("canShare", d => !(d && d.files));
    })();
    """

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground
        let conf = WKWebViewConfiguration()
        conf.setURLSchemeHandler(AppFiles(), forURLScheme: AppFiles.scheme)
        conf.allowsInlineMediaPlayback = true
        conf.preferences.javaScriptCanOpenWindowsAutomatically = true  // "Ask Claude" opens a window after some work
        conf.userContentController.addUserScript(WKUserScript(source: Self.bridge, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        conf.userContentController.add(self, name: "app")
        web = WKWebView(frame: view.bounds, configuration: conf)
        web.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        web.isOpaque = false
        web.backgroundColor = .systemBackground
        web.scrollView.contentInsetAdjustmentBehavior = .never  // the page keeps clear of the notch itself
        web.navigationDelegate = self
        web.uiDelegate = self
        view.addSubview(web)
        web.load(URLRequest(url: AppFiles.start))
    }

    // MARK: copy and share

    func userContentController(_ c: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let m = message.body as? [String: String] else { return }
        if let text = m["copy"] { UIPasteboard.general.string = text }
        if let text = m["share"] { share([text]) }
        #if DEBUG
        if let result = m["test"] { SelfTest.note("result", result) }
        #endif
    }

    private func share(_ items: [Any]) {
        let sheet = UIActivityViewController(activityItems: items, applicationActivities: nil)
        sheet.popoverPresentationController?.sourceView = view
        sheet.popoverPresentationController?.sourceRect = CGRect(x: view.bounds.midX, y: view.bounds.maxY - 80, width: 1, height: 1)
        present(sheet, animated: true)
    }

    // MARK: links and files

    func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        guard let url = action.request.url else { return decisionHandler(.cancel) }
        if action.shouldPerformDownload { return decisionHandler(.download) }
        if url.scheme == AppFiles.scheme || url.scheme == "blob" || url.scheme == "about" { return decisionHandler(.allow) }
        outside(url)
        decisionHandler(.cancel)
    }

    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration, for action: WKNavigationAction,
                 windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let url = action.request.url { outside(url) }
        return nil
    }

    /// Opens Claude's or ChatGPT's own app when it is installed, else Safari.
    private func outside(_ url: URL) {
        guard ["https", "http", "mailto"].contains(url.scheme ?? "") else { return }
        #if DEBUG
        SelfTest.note("opened", url.absoluteString)
        #endif
        UIApplication.shared.open(url)
    }

    func webView(_ webView: WKWebView, navigationAction: WKNavigationAction, didBecome download: WKDownload) {
        download.delegate = self
    }

    func download(_ download: WKDownload, decideDestinationUsing response: URLResponse, suggestedFilename name: String,
                  completionHandler: @escaping (URL?) -> Void) {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let file = folder.appendingPathComponent(name)
        saved[ObjectIdentifier(download)] = file
        completionHandler(file)
    }

    func downloadDidFinish(_ download: WKDownload) {
        guard let file = saved.removeValue(forKey: ObjectIdentifier(download)) else { return }
        #if DEBUG
        SelfTest.note("saved", file.lastPathComponent + " " + ((try? String(contentsOf: file, encoding: .utf8)) ?? "?"))
        #endif
        share([file])
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        webView.load(URLRequest(url: AppFiles.start))
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        #if DEBUG
        SelfTest.run(in: webView)
        #endif
    }

    // MARK: the page's own dialogs

    private func dialog(_ text: String, _ make: (UIAlertController) -> Void) {
        let a = UIAlertController(title: nil, message: text, preferredStyle: .alert)
        make(a)
        (presentedViewController ?? self).present(a, animated: true)
    }

    private var persian: Bool { Locale.preferredLanguages.first?.hasPrefix("fa") == true }
    private var ok: String { persian ? "باشه" : "OK" }
    private var cancel: String { persian ? "لغو" : "Cancel" }

    func webView(_ w: WKWebView, runJavaScriptAlertPanelWithMessage m: String, initiatedByFrame f: WKFrameInfo, completionHandler done: @escaping () -> Void) {
        dialog(m) { $0.addAction(UIAlertAction(title: ok, style: .default) { _ in done() }) }
    }

    func webView(_ w: WKWebView, runJavaScriptConfirmPanelWithMessage m: String, initiatedByFrame f: WKFrameInfo, completionHandler done: @escaping (Bool) -> Void) {
        dialog(m) {
            $0.addAction(UIAlertAction(title: cancel, style: .cancel) { _ in done(false) })
            $0.addAction(UIAlertAction(title: ok, style: .default) { _ in done(true) })
        }
    }

    func webView(_ w: WKWebView, runJavaScriptTextInputPanelWithPrompt m: String, defaultText: String?, initiatedByFrame f: WKFrameInfo,
                 completionHandler done: @escaping (String?) -> Void) {
        dialog(m) { a in
            a.addTextField { $0.text = defaultText }
            a.addAction(UIAlertAction(title: cancel, style: .cancel) { _ in done(nil) })
            a.addAction(UIAlertAction(title: ok, style: .default) { _ in done(a.textFields?.first?.text ?? "") })
        }
    }
}
