package fr.stephan.mplume

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/**
 * Zone d'écriture, en px de la vue. Le trait appartient à la zone où le stylet se pose.
 * (left, base) : origine des mm ; unit : px par mm du gabarit ; xOff : décalage en mm (lignes de texte mises bout à bout).
 */
class Zone(val l: Float, val t: Float, val r: Float, val b: Float, val left: Float, val base: Float, val unit: Float, val xOff: Float = 0f) {
    fun contains(x: Float, y: Float) = x >= l && x < r && y >= t && y < b
    fun dist(x: Float, y: Float) = maxOf(l - x, 0f, x - r) + maxOf(t - y, 0f, y - b)
}

class Geo(val zones: List<Zone>, val guides: (Canvas) -> Unit)

class Placed(val zone: Int, val stroke: Stroke)

/**
 * Surface d'écriture : seul le stylet écrit (doigts et paume ignorés).
 * Les traits terminés sont gardés dans une image ; seul le trait en cours est redessiné.
 */
@SuppressLint("ViewConstructor")
class Pad(context: Context) : View(context) {
    var onStroke: (Int, Stroke) -> Unit = { _, _ -> }
    var onDown: () -> Unit = {}
    private var geoFn: (Int, Int) -> Geo = { _, _ -> Geo(emptyList()) {} }
    private var geo = Geo(emptyList()) {}
    private var placed: List<Placed> = emptyList()
    private var key: Any? = null
    private var paperColor = 0
    private var inkColor = 0
    private var cache: Bitmap? = null
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmp = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Épaisseur relative du trait (signature : fin, normal, épais). */
    private var weight = 1f

    fun set(key: Any, paper: Int, ink: Int, weight: Float, geoFn: (Int, Int) -> Geo, strokes: List<Placed>) {
        val restyle = key != this.key || paper != paperColor || ink != inkColor || weight != this.weight
        val old = placed
        this.key = key; this.geoFn = geoFn; paperColor = paper; inkColor = ink; this.weight = weight; placed = strokes
        if (restyle || cache == null) { rebuild(); return }
        if (same(old, strokes)) return
        if (strokes.size == old.size + 1 && same(old, strokes.subList(0, old.size))) {
            cache?.let { drawPlaced(Canvas(it), strokes.last()) }; invalidate()
        } else rebuild()
    }

    private fun same(a: List<Placed>, b: List<Placed>) = a.size == b.size && a.indices.all { a[it].stroke === b[it].stroke && a[it].zone == b[it].zone }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = rebuild()

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); cache = null }

    private fun rebuild() {
        if (width == 0 || height == 0) return
        geo = geoFn(width, height)
        val c = cache?.takeIf { it.width == width && it.height == height } ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { cache = it }
        val canvas = Canvas(c)
        canvas.drawColor(paperColor)
        geo.guides(canvas)
        placed.forEach { drawPlaced(canvas, it) }
        invalidate()
    }

    private fun drawPlaced(c: Canvas, p: Placed) { geo.zones.getOrNull(p.zone)?.let { drawStroke(c, p.stroke.p, p.stroke.n, it) } }

    private fun drawStroke(c: Canvas, p: FloatArray, n: Int, z: Zone) {
        if (n == 0) return
        val base = Measure.NIB * weight * z.unit * if (z.xOff != 0f || zoneIsText) TEXT_RATIO else 1f
        fun px(i: Int) = z.left + (p[i * 5] - z.xOff) * z.unit
        fun py(i: Int) = z.base + p[i * 5 + 1] * z.unit
        if (n == 1) { dot.color = inkColor; c.drawCircle(px(0), py(0), Measure.inkWidth(base, p[3]) / 2, dot); return }
        pen.color = inkColor
        for (i in 1 until n) {
            pen.strokeWidth = Measure.inkWidth(base, (p[(i - 1) * 5 + 3] + p[i * 5 + 3]) / 2)
            c.drawLine(px(i - 1), py(i - 1), px(i), py(i), pen)
        }
    }

    /** Lignes de texte : hauteur d'x de 4 mm au lieu de 6, l'épaisseur suit. */
    var zoneIsText = false
    private val TEXT_RATIO = 4f / 6f

    override fun onDraw(canvas: Canvas) {
        cache?.let { canvas.drawBitmap(it, 0f, 0f, bmp) }
        val z = geo.zones.getOrNull(zone) ?: return
        if (count > 0) drawStroke(canvas, live, count / 5, z)
    }

    // ---- Saisie
    private var active = -1
    private var zone = -1
    private var start = 0L
    private var live = FloatArray(5 * 256)
    private var count = 0

    private fun add(z: Zone, x: Float, y: Float, time: Long, pressure: Float, tiltRad: Float) {
        if (count + 5 > live.size) live = live.copyOf(live.size * 2)
        live[count++] = (x - z.left) / z.unit + z.xOff
        live[count++] = (y - z.base) / z.unit
        live[count++] = (time - start).toFloat()
        live[count++] = pressure.coerceIn(0f, 1f)
        live[count++] = Math.toDegrees(tiltRad.toDouble()).toFloat()
    }

    private fun isPen(e: MotionEvent, i: Int) = e.getToolType(i) == MotionEvent.TOOL_TYPE_STYLUS

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val index = e.actionIndex
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (active >= 0 || !isPen(e, index)) return true
                val x = e.getX(index); val y = e.getY(index)
                val zi = geo.zones.indexOfFirst { it.contains(x, y) }.takeIf { it >= 0 }
                    ?: geo.zones.indices.minByOrNull { geo.zones[it].dist(x, y) } ?: return true
                active = e.getPointerId(index); zone = zi; count = 0; start = e.eventTime
                requestUnbufferedDispatch(e)
                parent?.requestDisallowInterceptTouchEvent(true)
                add(geo.zones[zi], x, y, e.eventTime, e.getPressure(index), e.getAxisValue(MotionEvent.AXIS_TILT, index))
                onDown(); invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val i = e.findPointerIndex(active)
                if (i < 0) return true
                val z = geo.zones[zone]
                for (h in 0 until e.historySize) add(z, e.getHistoricalX(i, h), e.getHistoricalY(i, h), e.getHistoricalEventTime(h),
                    e.getHistoricalPressure(i, h), e.getHistoricalAxisValue(MotionEvent.AXIS_TILT, i, h))
                add(z, e.getX(i), e.getY(i), e.eventTime, e.getPressure(i), e.getAxisValue(MotionEvent.AXIS_TILT, i))
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                if (active < 0 || e.getPointerId(index) != active) return true
                val cancelled = e.actionMasked == MotionEvent.ACTION_CANCEL || e.flags and MotionEvent.FLAG_CANCELED != 0
                val z = zone
                active = -1
                if (!cancelled && count > 0) {
                    val s = Stroke(live.copyOf(count))
                    // Le trait est d'abord posé dans l'image, puis remis à l'appli qui le range.
                    cache?.let { drawStroke(Canvas(it), s.p, s.n, geo.zones[z]) }
                    placed = placed + Placed(z, s)
                    count = 0; zone = -1
                    onStroke(z, s)
                } else { count = 0; zone = -1 }
                invalidate()
            }
        }
        return true
    }

    companion object {
        /** Guides de la maquette, en px : capitales (pointillé), hauteur d'x (tirets), ligne de base (plein), jambages (pointillé). */
        fun guides(c: Canvas, x1: Float, x2: Float, b: Float, u: Float, k: Float, g1: Int, g2: Int, labels: Int = 0, mu: Int = 0) {
            val dotted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = g2; strokeWidth = 1.2f * k; style = Paint.Style.STROKE; pathEffect = DashPathEffect(floatArrayOf(2f * k, 5f * k), 0f) }
            val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = g2; strokeWidth = 1.5f * k; style = Paint.Style.STROKE; pathEffect = DashPathEffect(floatArrayOf(8f * k, 6f * k), 0f) }
            val solid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = g1; strokeWidth = 2f * k }
            c.drawLine(x1, b - 1.5f * u, x2, b - 1.5f * u, dotted)
            c.drawLine(x1, b - u, x2, b - u, dashed)
            c.drawLine(x1, b, x2, b, solid)
            c.drawLine(x1, b + u * 2f / 3f, x2, b + u * 2f / 3f, dotted)
            if (labels != 0) {
                val t = label(k, mu).apply { textAlign = Paint.Align.RIGHT }
                c.drawText("x", x1 - 8 * k, b - u + 5 * k, t)
                c.drawText("base", x1 - 8 * k, b + 5 * k, t)
            }
        }

        fun label(k: Float, color: Int, bold: Boolean = false, size: Float = 13f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; textSize = size * k; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }
}
