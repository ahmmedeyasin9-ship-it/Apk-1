package com.archer.ai

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class OrbView(ctx: Context) : View(ctx) {
    enum class State { IDLE, LISTENING, THINKING, SPEAKING }

    var state = State.IDLE
    private val n = 420
    private val px = FloatArray(n); private val py = FloatArray(n); private val pz = FloatArray(n)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private var t = 0f

    init {
        val ga = (PI * (3 - sqrt(5.0))).toFloat()
        for (i in 0 until n) {
            val y = 1f - 2f * (i + 0.5f) / n
            val r = sqrt(1f - y * y)
            val th = ga * i
            px[i] = cos(th) * r; py[i] = y; pz[i] = sin(th) * r
        }
    }

    override fun onDraw(c: Canvas) {
        t += when (state) { State.IDLE -> 0.01f; State.LISTENING -> 0.025f; State.THINKING -> 0.06f; State.SPEAKING -> 0.04f }
        val cx = width / 2f; val cy = height / 2f
        val base = minOf(width, height) * 0.38f
        val pulse = when (state) {
            State.SPEAKING -> 1f + 0.07f * sin(t * 12f)
            State.LISTENING -> 1f + 0.03f * sin(t * 6f)
            else -> 1f
        }
        val r = base * pulse
        val accent = when (state) {
            State.LISTENING -> Color.parseColor("#00FF66")
            State.THINKING -> Color.parseColor("#00E5FF")
            State.SPEAKING -> Color.parseColor("#FF8A00")
            else -> Color.parseColor("#FFC107")
        }
        ring.color = accent; ring.alpha = 160
        c.drawOval(cx - r * 1.12f, cy - r * 0.45f, cx + r * 1.12f, cy + r * 0.45f, ring)
        c.save(); c.rotate(-30f, cx, cy)
        c.drawOval(cx - r * 1.12f, cy - r * 0.45f, cx + r * 1.12f, cy + r * 0.45f, ring)
        c.restore()
        val ca = cos(t); val sa = sin(t)
        for (i in 0 until n) {
            val x = px[i] * ca + pz[i] * sa
            val z = -px[i] * sa + pz[i] * ca
            val depth = (z + 1f) / 2f
            dot.color = accent
            dot.alpha = (60 + 195 * depth).toInt()
            c.drawCircle(cx + x * r, cy + py[i] * r, 1.5f + 2.2f * depth, dot)
        }
        postInvalidateOnAnimation()
    }
}
