import SwiftUI
import ComposeApp

/// Aletsch Navi on iOS: the whole app is Compose (the Kotlin framework ComposeApp); this only gives it the screen.
@main
struct AletschNaviApp: App {
    var body: some Scene {
        WindowGroup {
            ComposeView().ignoresSafeArea()
        }
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
