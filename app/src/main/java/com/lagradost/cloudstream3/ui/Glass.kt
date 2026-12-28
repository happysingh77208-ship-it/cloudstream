package com.lagradost.cloudstream3.ui

import android.content.Context
import android.graphics.*
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import com.lagradost.cloudstream3.utils.UIHelper.toPx

/** Records its children into a RenderNode so GlassView can reuse them as its backdrop. */
class GlassSource(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    val node: Any? = if (Build.VERSION.SDK_INT >= 31) RenderNode("glassSource") else null

    override fun dispatchDraw(canvas: Canvas) {
        if (Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated) return super.dispatchDraw(canvas)
        val n = node as RenderNode
        n.setPosition(0, 0, width, height)
        val c = n.beginRecording()
        try { super.dispatchDraw(c) } finally { n.endRecording() }
        canvas.drawRenderNode(n)
    }
}

/** Blur (Android 12+) and refraction with dispersion (Android 13+). */
class GlassView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var source: GlassSource? = null
    private var radius = 0f

    init {
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, radius)
        }
        clipToOutline = true
    }

    fun update() {
        radius = DevOptions.get(context, "dev_nav_radius").toPx.toFloat()
        invalidateOutline()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val s = source ?: return
        if (Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated || width == 0) return
        val glass = RenderNode("glass")
        glass.setPosition(0, 0, width, height)
        val c = glass.beginRecording()
        c.translate((s.left - left).toFloat(), (s.top - top).toFloat())
        c.drawRenderNode(s.node as RenderNode)
        glass.endRecording()
        val frost = DevOptions.get(context, "dev_frost").toFloat()
        var effect = RenderEffect.createBlurEffect(frost, frost, Shader.TileMode.CLAMP)
        if (Build.VERSION.SDK_INT >= 33) effect = RenderEffect.createChainEffect(lens(), effect)
        glass.setRenderEffect(effect)
        canvas.drawRenderNode(glass)
    }

    @RequiresApi(33)
    private fun lens(): RenderEffect {
        val shader = RuntimeShader(SHADER)
        shader.setFloatUniform("size", width.toFloat(), height.toFloat())
        shader.setFloatUniform("corner", radius.coerceAtMost(height / 2f))
        shader.setFloatUniform("depth", DevOptions.get(context, "dev_depth").toPx.toFloat())
        shader.setFloatUniform("bend", DevOptions.get(context, "dev_refraction").toPx.toFloat())
        shader.setFloatUniform("disp", DevOptions.get(context, "dev_dispersion") / 200f)
        return RenderEffect.createRuntimeShaderEffect(shader, "img")
    }

    private companion object {
        const val SHADER = """
            uniform shader img;
            uniform float2 size;
            uniform float corner;
            uniform float depth;
            uniform float bend;
            uniform float disp;
            half4 main(float2 p) {
                float2 c = p - size * 0.5;
                float2 q = abs(c) - size * 0.5 + corner;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - corner;
                float k = clamp(1.0 + d / depth, 0.0, 1.0);
                float2 o = -normalize(c + 0.001) * k * k * bend;
                half4 g = img.eval(p + o);
                return half4(img.eval(p + o * (1.0 + disp)).r, g.g, img.eval(p + o * (1.0 - disp)).b, g.a);
            }
        """
    }
}
