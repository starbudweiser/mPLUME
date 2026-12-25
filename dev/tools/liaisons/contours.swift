// Tracés harmonisés (JSON : {clé: [[[x, y, t, p, …]]]}, mm, y vers le bas) → contours comme FontBuilder.kt (75 unités par mm, y vers le haut).
import CoreGraphics
import Foundation
let d = try! JSONSerialization.jsonObject(with: Data(contentsOf: URL(fileURLWithPath: CommandLine.arguments[1]))) as! [String: [[[Double]]]]
func dp(_ p: [CGPoint], _ tol: Double) -> [CGPoint] {
    guard p.count > 4 else { return p }
    var keep = [Bool](repeating: false, count: p.count); keep[0] = true; keep[p.count - 1] = true
    let far = p.indices.max { hypot(p[$0].x - p[0].x, p[$0].y - p[0].y) < hypot(p[$1].x - p[0].x, p[$1].y - p[0].y) }!
    keep[far] = true; var st = [(0, far), (far, p.count - 1)]
    while let (a, b) = st.popLast() {
        if b <= a + 1 { continue }
        let dx = p[b].x - p[a].x, dy = p[b].y - p[a].y, l = max(1e-3, hypot(dx, dy)); var best = -1, m = tol
        for k in a + 1..<b { let e = abs((p[k].x - p[a].x) * dy - (p[k].y - p[a].y) * dx) / l; if e > m { m = e; best = k } }
        if best >= 0 { keep[best] = true; st += [(a, best), (best, b)] }
    }
    return p.indices.filter { keep[$0] }.map { p[$0] }
}
var out: [String: [[[Int]]]] = [:]
for (k, strokes) in d {
    let sh = CGMutablePath()
    for s in strokes {
        var q: (Double, Double, Double)?
        for (i, a) in s.enumerated() {
            let x = a[0] * 75, y = -a[1] * 75, w = 0.66 * (0.4 + 1.1 * min(1, max(0, a[3]))) * 75
            if let q, hypot(x - q.0, y - q.1) < 2, i < s.count - 1 { continue }
            sh.addEllipse(in: CGRect(x: x - w / 2, y: y - w / 2, width: w, height: w))
            if let q { let l = hypot(x - q.0, y - q.1); if l > 0.01 { let nx = -(y - q.1) / l, ny = (x - q.0) / l
                let v = [CGPoint(x: q.0 - nx * q.2 / 2, y: q.1 - ny * q.2 / 2), CGPoint(x: x - nx * w / 2, y: y - ny * w / 2), CGPoint(x: x + nx * w / 2, y: y + ny * w / 2), CGPoint(x: q.0 + nx * q.2 / 2, y: q.1 + ny * q.2 / 2)]
                sh.move(to: v[0]); v.dropFirst().forEach { sh.addLine(to: $0) }; sh.closeSubpath() } }
            q = (x, y, w)
        }
    }
    let u = sh.normalized(using: .winding).flattened(threshold: 0.6)
    var cs: [[CGPoint]] = []
    u.applyWithBlock { e in switch e.pointee.type { case .moveToPoint: cs.append([e.pointee.points[0]]); case .addLineToPoint: cs[cs.count - 1].append(e.pointee.points[0]); default: break } }
    out[k] = cs.compactMap { c in
        var r: [[Int]] = []; for p in dp(c, 1.2) { let q = [Int(p.x.rounded()), Int(p.y.rounded())]; if r.last != q { r.append(q) } }
        while r.count > 1, r.first == r.last { r.removeLast() }
        guard r.count > 2 else { return nil }
        var a = 0; for i in r.indices { let j = (i + 1) % r.count; a += r[i][0] * r[j][1] - r[j][0] * r[i][1] }
        return abs(a) > 16 ? r : nil }
}
try! JSONSerialization.data(withJSONObject: out).write(to: URL(fileURLWithPath: CommandLine.arguments[2]))
