package fr.stephan.mplume

import android.view.MotionEvent

/**
 * Tri des touchers avant l'interface : la main posée sur l'écran ne doit rien déclencher.
 *
 * - Le stylet passe toujours.
 * - Sur les écrans d'écriture, le doigt et la paume sont ignorés.
 * - Ailleurs, ils le sont aussi quand le stylet survole ou touche l'écran depuis moins de [PEN_NEAR_MS],
 *   et quand la surface d'appui est celle d'une paume.
 * - Si le stylet arrive pendant un geste du doigt déjà accepté, ce geste est annulé.
 *
 * [filter] renvoie les événements à remettre à la fenêtre (souvent l'événement d'origine, tel quel).
 */
class PalmGuard(private val writing: () -> Boolean) {
    private var lastPen = 0L
    private val allowed = LinkedHashSet<Int>()
    private var penInStream = false

    fun pen(e: MotionEvent) { if ((0 until e.pointerCount).any { isPen(e, it) }) lastPen = e.eventTime }

    fun filter(e: MotionEvent): List<MotionEvent> {
        pen(e)
        val out = ArrayList<MotionEvent>(2)
        val am = e.actionMasked
        if (am == MotionEvent.ACTION_DOWN) { allowed.clear(); penInStream = false }
        val idx = e.actionIndex
        val id = e.getPointerId(idx)
        when (am) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (isPen(e, idx)) {
                    if (!penInStream && allowed.isNotEmpty()) {
                        // Le stylet arrive alors qu'un doigt agissait : on annule ce geste.
                        build(e, allowed, MotionEvent.ACTION_CANCEL, -1)?.let { out += it }
                        allowed.clear()
                    }
                    penInStream = true
                    allowed += id
                } else if (!penInStream && !blocked(e, idx)) allowed += id
                if (id in allowed) {
                    val action = if (allowed.size == 1) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN
                    build(e, allowed, action, id)?.let { out += it }
                } else if (allowed.isNotEmpty()) build(e, allowed, MotionEvent.ACTION_MOVE, -1)?.let { out += it }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (id in allowed) {
                    val action = if (allowed.size == 1) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP
                    build(e, allowed, action, id)?.let { out += it }
                    allowed -= id
                }
                if (am == MotionEvent.ACTION_UP) { allowed.clear(); penInStream = false }
            }
            MotionEvent.ACTION_CANCEL -> {
                if (allowed.isNotEmpty()) build(e, allowed, MotionEvent.ACTION_CANCEL, -1)?.let { out += it }
                allowed.clear(); penInStream = false
            }
            else -> if (allowed.isNotEmpty()) build(e, allowed, am, -1)?.let { out += it }
        }
        return out
    }

    private fun blocked(e: MotionEvent, i: Int): Boolean {
        if (e.getToolType(i) == TOOL_TYPE_PALM) return true
        if (writing()) return true
        if (e.eventTime - lastPen < PEN_NEAR_MS) return true
        return e.getTouchMajor(i) > PALM_PX
    }

    /** Copie de [e] réduite aux pointeurs [keep], avec l'action [action] portée par [actionId]. Historique conservé. */
    private fun build(e: MotionEvent, keep: Set<Int>, action: Int, actionId: Int): MotionEvent? {
        val idx = (0 until e.pointerCount).filter { e.getPointerId(it) in keep }
        if (idx.isEmpty()) return null
        if (idx.size == e.pointerCount && action == e.actionMasked && (actionId < 0 || e.getPointerId(e.actionIndex) == actionId)) {
            return MotionEvent.obtain(e)
        }
        val props = Array(idx.size) { MotionEvent.PointerProperties().also { p -> e.getPointerProperties(idx[it], p) } }
        val pos = if (actionId < 0) 0 else idx.indexOfFirst { e.getPointerId(it) == actionId }.coerceAtLeast(0)
        val act = if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP)
            action or (pos shl MotionEvent.ACTION_POINTER_INDEX_SHIFT) else action
        fun coords(h: Int) = Array(idx.size) { k ->
            MotionEvent.PointerCoords().also { c -> if (h < 0) e.getPointerCoords(idx[k], c) else e.getHistoricalPointerCoords(idx[k], h, c) }
        }
        val hs = if (action == MotionEvent.ACTION_MOVE) e.historySize else 0
        val first = if (hs > 0) coords(0) else coords(-1)
        val t0 = if (hs > 0) e.getHistoricalEventTime(0) else e.eventTime
        val m = MotionEvent.obtain(e.downTime, t0, act, idx.size, props, first, e.metaState, e.buttonState,
            e.xPrecision, e.yPrecision, e.deviceId, e.edgeFlags, e.source, e.flags)
        if (hs > 0) {
            for (h in 1 until hs) m.addBatch(e.getHistoricalEventTime(h), coords(h), e.metaState)
            m.addBatch(e.eventTime, coords(-1), e.metaState)
        }
        return m
    }

    companion object {
        const val PEN_NEAR_MS = 1500L
            /** Diamètre d'appui au-delà duquel c'est une paume, pas un doigt (px ; 200 px ≈ 16 mm à 320 ppp). */
        const val PALM_PX = 200f
        private const val TOOL_TYPE_PALM = 5
        fun isPen(e: MotionEvent, i: Int) = e.getToolType(i).let { it == MotionEvent.TOOL_TYPE_STYLUS || it == MotionEvent.TOOL_TYPE_ERASER }
    }
}
