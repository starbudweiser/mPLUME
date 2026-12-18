import Foundation
// Récepteur d'essai : même code que mFONTS, sans l'interface. Écrit le code de jumelage et les fichiers reçus.
// --dossier <chemin> : où écrire code.txt (sinon le dossier courant).
let args = CommandLine.arguments
let dossier = args.firstIndex(of: "--dossier").map { args[$0 + 1] } ?? FileManager.default.currentDirectoryPath
if args.contains("--dossier") { freopen(dossier + "/recv.log", "a", stdout); freopen(dossier + "/recv.log", "a", stderr) }
setvbuf(stdout, nil, _IOLBF, 0)
MainActor.assumeIsolated {
    let link = PlumeLink.shared
    link.onReceive = { url in print("REÇU \(url.path)"); fflush(stdout) }
    link.start(bluetooth: CommandLine.arguments.contains("--ble"), wifi: !CommandLine.arguments.contains("--sans-wifi"))
    var last: String?
    Timer.scheduledTimer(withTimeInterval: 0.3, repeats: true) { _ in
        MainActor.assumeIsolated {
            // Essais : --accepter / --refuser répondent à la demande d'accord ; sans option, personne ne répond.
            if link.approval != nil {
                if CommandLine.arguments.contains("--accepter") { print("ACCORD oui"); link.answer(true) }
                else if CommandLine.arguments.contains("--refuser") { print("ACCORD non"); link.answer(false) }
            }
            if link.code != last { last = link.code; if let c = link.code { print("CODE \(c)"); fflush(stdout); try? c.write(toFile: dossier + "/code.txt", atomically: true, encoding: .utf8) } }
        }
    }
    Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { _ in
        MainActor.assumeIsolated { print("ÉTAT ble=\(link.bluetooth) wifi=\(link.wifi) demande=\(link.approval ?? "-")") }
    }
    print("PRÊT ble=\(CommandLine.arguments.contains("--ble")) wifi=\(link.wifi) appareils=\(link.devices.count)"); fflush(stdout)
}
RunLoop.main.run()
