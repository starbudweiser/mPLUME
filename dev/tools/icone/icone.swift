// Icône de mPLUME en 1024 px : squircle de 824 px, aplat vert Android (#1EA45B), plume blanche.
// Même dessin que res/drawable/ic_plume.xml (unités 108 de l'icône adaptative ; zone visible 72).
import AppKit
import CoreGraphics

let S = 1024.0, side = 824.0, k = side / 72.0
let ctx = CGContext(data: nil, width: Int(S), height: Int(S), bitsPerComponent: 8, bytesPerRow: 0,
                    space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
ctx.translateBy(x: 0, y: S); ctx.scaleBy(x: 1, y: -1)              // y vers le bas, comme le vecteur Android
let green = CGColor(srgbRed: 0x1E / 255.0, green: 0xA4 / 255.0, blue: 0x5B / 255.0, alpha: 1), white = CGColor(gray: 1, alpha: 1)
let o = (S - side) / 2
ctx.addPath(CGPath(roundedRect: CGRect(x: o, y: o, width: side, height: side), cornerWidth: side * 0.2237, cornerHeight: side * 0.2237, transform: nil))
ctx.setFillColor(green); ctx.fillPath()
// Repère : unités du vecteur → pixels (54, 54 au centre).
ctx.translateBy(x: S / 2 - 54 * k, y: S / 2 - 54 * k); ctx.scaleBy(x: k, y: k)
ctx.saveGState()
ctx.translateBy(x: 0, y: -3); ctx.translateBy(x: 54, y: 50); ctx.rotate(by: 38 * .pi / 180); ctx.translateBy(x: -54, y: -50)
let nib = CGMutablePath()
nib.move(to: CGPoint(x: 54, y: 80)); nib.addLine(to: CGPoint(x: 41, y: 56))
nib.addCurve(to: CGPoint(x: 42.5, y: 43.5), control1: CGPoint(x: 39, y: 52), control2: CGPoint(x: 39, y: 47))
nib.addLine(to: CGPoint(x: 46, y: 40)); nib.addLine(to: CGPoint(x: 46, y: 29)); nib.addLine(to: CGPoint(x: 62, y: 29)); nib.addLine(to: CGPoint(x: 62, y: 40))
nib.addLine(to: CGPoint(x: 65.5, y: 43.5)); nib.addCurve(to: CGPoint(x: 67, y: 56), control1: CGPoint(x: 69, y: 47), control2: CGPoint(x: 69, y: 52)); nib.closeSubpath()
ctx.addPath(nib); ctx.setFillColor(white); ctx.fillPath()
ctx.setStrokeColor(green); ctx.setLineWidth(2.6); ctx.setLineCap(.round)
ctx.move(to: CGPoint(x: 54, y: 78)); ctx.addLine(to: CGPoint(x: 54, y: 59)); ctx.strokePath()
ctx.setFillColor(green); ctx.fillEllipse(in: CGRect(x: 54 - 3.6, y: 52.5 - 3.6, width: 7.2, height: 7.2))
ctx.restoreGState()
let wave = CGMutablePath()
wave.move(to: CGPoint(x: 36, y: 77))
wave.addCurve(to: CGPoint(x: 50, y: 77), control1: CGPoint(x: 41, y: 72), control2: CGPoint(x: 45, y: 81))
wave.addCurve(to: CGPoint(x: 64, y: 77), control1: CGPoint(x: 55, y: 73), control2: CGPoint(x: 59, y: 72))
wave.addCurve(to: CGPoint(x: 74, y: 76), control1: CGPoint(x: 69, y: 82), control2: CGPoint(x: 71, y: 80))
ctx.addPath(wave); ctx.setStrokeColor(white); ctx.setLineWidth(3.4); ctx.setLineJoin(.round); ctx.strokePath()
let out = CommandLine.arguments.count > 1 ? CommandLine.arguments[1] : "assets/icone-1024.png"
try! NSBitmapImageRep(cgImage: ctx.makeImage()!).representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: out))
print("écrit \(out)")
