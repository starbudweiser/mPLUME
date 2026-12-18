// Contrôle d'une police produite par mPLUME : ouverture par CoreText, glyphes, cmap, tables, rendu.
import CoreText
import Foundation

let path = CommandLine.arguments[1]
let data = try! Data(contentsOf: URL(fileURLWithPath: path))
guard let descs = CTFontManagerCreateFontDescriptorsFromData(data as CFData) as? [CTFontDescriptor], let d = descs.first else {
    print("ÉCHEC : CoreText n'ouvre pas \(path)"); exit(1)
}
let font = CTFontCreateWithFontDescriptor(d, 48, nil)
let n = CTFontGetGlyphCount(font)
let name = CTFontCopyFullName(font) as String
var chars: [UniChar] = Array("abcdeÉÊñ09".utf16)
var glyphs = [CGGlyph](repeating: 0, count: chars.count)
CTFontGetGlyphsForCharacters(font, &chars, &glyphs, chars.count)
let mapped = zip("abcdeÉÊñ09", glyphs).map { "\($0.0)→\($0.1)" }.joined(separator: " ")
let arr = CTFontCopyAvailableTables(font, [])!
func tagName(_ t: Int) -> String {
    let b: [UInt8] = [UInt8((t >> 24) & 255), UInt8((t >> 16) & 255), UInt8((t >> 8) & 255), UInt8(t & 255)]
    return String(bytes: b, encoding: .ascii) ?? "?"
}
var tags: [String] = []
for i in 0..<CFArrayGetCount(arr) { tags.append(tagName(unsafeBitCast(CFArrayGetValueAtIndex(arr, i), to: Int.self))) }
// Rendu : la phrase doit produire de l'encre.
let ctx = CGContext(data: nil, width: 900, height: 120, bitsPerComponent: 8, bytesPerRow: 0, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: 0)!
ctx.setFillColor(gray: 1, alpha: 1); ctx.fill(CGRect(x: 0, y: 0, width: 900, height: 120))
let line = CTLineCreateWithAttributedString(NSAttributedString(string: "abcd 0123 aaaa", attributes: [kCTFontAttributeName as NSAttributedString.Key: font]))
ctx.textPosition = CGPoint(x: 10, y: 40); CTLineDraw(line, ctx)
let px = ctx.data!.bindMemory(to: UInt8.self, capacity: ctx.bytesPerRow * 120)
var ink = 0; for i in 0..<(ctx.bytesPerRow * 120) where px[i] < 128 { ink += 1 }
// calt : « aaaa » doit faire alterner les tracés (glyphes différents).
let run = (CTLineGetGlyphRuns(line) as! [CTRun])[0]
var rg = [CGGlyph](repeating: 0, count: CTRunGetGlyphCount(run)); CTRunGetGlyphs(run, CFRange(location: 0, length: 0), &rg)
let aaaa = rg.suffix(4).map(String.init).joined(separator: ",")
print("OK · \(URL(fileURLWithPath: path).lastPathComponent) · « \(name) » · \(n) glyphes · tables \(tags.sorted().joined(separator: " ")) · \(mapped) · encre \(ink) px · aaaa → \(aaaa)")
if ink < 200 || glyphs.prefix(5).contains(0) { print("ÉCHEC : rendu vide ou lettres absentes"); exit(1) }
