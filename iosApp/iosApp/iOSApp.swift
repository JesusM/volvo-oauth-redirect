import SwiftUI
import Shared

@main
struct iOSApp: App {
    private let graph: AppGraph = {
        let info = Bundle.main.infoDictionary ?? [:]
        func value(_ key: String) -> String { info[key] as? String ?? "" }
        return MainViewControllerKt.createAppGraph(
            clientId: value("VolvoClientId"),
            clientSecret: value("VolvoClientSecret"),
            apiKey: value("VolvoApiKey"),
            redirectUri: value("VolvoRedirectUri")
        )
    }()

    var body: some Scene {
        WindowGroup {
            ComposeView(graph: graph)
                .ignoresSafeArea()
                // com.jesusm.volcontroller://oauth2redirect links from the redirect page.
                .onOpenURL { url in graph.handleAppLink(uri: url.absoluteString) }
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    let graph: AppGraph

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(graph: graph)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
