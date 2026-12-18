import Foundation
// Récepteur d'essai : même code que mFONTS, sans l'interface. Écrit le code de jumelage et les fichiers reçus.
MainActor.assumeIsolated {
    let link = PlumeLink.shared
    link.onReceive = { url in print("REÇU \(url.path)"); fflush(stdout) }
    link.start(bluetooth: CommandLine.arguments.contains("--ble"))
    var last: String?
    Timer.scheduledTimer(withTimeInterval: 0.3, repeats: true) { _ in
        MainActor.assumeIsolated {
            // Essais : --accepter / --refuser répondent à la demande d'accord ; sans option, personne ne répond.
            if link.approval != nil {
                if CommandLine.arguments.contains("--accepter") { print("ACCORD oui"); link.answer(true) }
                else if CommandLine.arguments.contains("--refuser") { print("ACCORD non"); link.answer(false) }
            }
            if link.code != last { last = link.code; if let c = link.code { print("CODE \(c)"); fflush(stdout); try? c.write(toFile: "code.txt", atomically: true, encoding: .utf8) } }
        }
    }
    print("PRÊT wifi=\(link.wifi) appareils=\(link.devices.count)"); fflush(stdout)
}
RunLoop.main.run()
