import Foundation
enum L { static func t(_ key: String, _ args: CVarArg...) -> String { args.isEmpty ? key : String(format: key, arguments: args) } }
