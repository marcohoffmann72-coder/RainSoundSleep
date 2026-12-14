package com.rainsoundsleep.app.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.rainsoundsleep.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.random.Random

/** The breathing drop: centre (0…1 of the screen), radius (part of the shorter side) and its colour. */
class Orb(val x: Float, val y: Float, val radius: Float, val color: Color)

/**
 * The app's backdrop: a window pane at night with rain on it. Drops cling to the glass and slowly
 * evaporate, bigger ones run down in little jerks and leave a wet trail; every drop is a tiny lens that
 * shows the blurred lights of the sleeping town behind it sharp and upside down. Lightning lights up
 * the sky behind the glass. Drawn by a shader on Android 13+, a painted still on older phones.
 *
 * Performance: the shader is rendered at [quality] of the screen resolution (the picture is soft by
 * nature, so 0.5–0.75 looks the same) and at [fps] frames a second; a calm page needs fewer.
 * [dim] darkens it behind text-heavy pages. [orb]: the breathing drop, read on every frame.
 */
@Composable
fun RainWindow(
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    flashes: Flow<Float>? = null,
    flashEnabled: Boolean = true,
    dim: Float = 0f,
    quality: Float = 0.6f,
    fps: Int = 30,
    orb: (() -> Orb?)? = null,
    animated: Boolean = true,
) {
    val flash = remember { Animatable(0f) }
    LaunchedEffect(flashes, flashEnabled) {
        if (flashes == null || !flashEnabled) return@LaunchedEffect
        flashes.collect { intensity ->
            launch {
                val peak = 0.35f + 0.65f * intensity
                // a real flash flickers: two or three quick pulses, then the sky fades back
                repeat(1 + Random.nextInt(3)) {
                    flash.snapTo(peak * (0.6f + Random.nextFloat() * 0.4f))
                    flash.animateTo(peak * 0.15f, tween(50 + Random.nextInt(60)))
                    delay(20L + Random.nextInt(70))
                }
                flash.snapTo(peak * 0.7f)
                flash.animateTo(0f, tween(700 + (500 * intensity).toInt()))
            }
        }
    }
    val still = painterResource(R.drawable.rain_window_still)
    if (Build.VERSION.SDK_INT >= 33 && !forceFallback && animated) {
        val shader = remember { runCatching { RuntimeShader(RAIN_WINDOW_AGSL) }.getOrNull() }
        if (shader != null) {
            RainWindowShader(shader, still, modifier, playing, flash, dim, quality, fps, orb)
            return
        }
    }
    // older phones: the same window as a painted still, with falling rain in front
    Box(modifier.fillMaxSize().background(Color(0xFF070B16))) {
        Canvas(Modifier.fillMaxSize()) { drawStill(still, flash.value, 0f, orb?.invoke()) }
        if (animated) RainCanvas(Modifier.fillMaxSize(), playing = playing, density = 40, color = Color(0xFF9FB8E0))
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color(0xFF04070D).copy(alpha = dim.coerceIn(0f, 1f))))
    }
}

/** Robolectric (screenshots) cannot run shaders. */
internal var forceFallback = false

/** The painted still (cropped to fill), lightning, dimming and a painted breathing drop. */
private fun DrawScope.drawStill(still: Painter, flash: Float, dim: Float, orb: Orb?) {
    with(still) {
        val sc = maxOf(size.width / intrinsicSize.width, size.height / intrinsicSize.height)
        val w = intrinsicSize.width * sc
        val h = intrinsicSize.height * sc
        translate((size.width - w) / 2f, (size.height - h) / 2f) { draw(androidx.compose.ui.geometry.Size(w, h)) }
    }
    if (flash > 0.001f) drawRect(Color(0xFFDDE6FF).copy(alpha = flash * 0.5f))
    if (dim > 0f) drawRect(Color(0xFF04070D).copy(alpha = dim.coerceIn(0f, 1f)))
    if (orb != null && orb.radius > 0f) {
        val c = Offset(orb.x * size.width, orb.y * size.height)
        val r = orb.radius * size.minDimension
        drawCircle(Brush.radialGradient(listOf(orb.color.copy(alpha = 0.28f), Color.Transparent), c, r * 1.9f), r * 1.9f, c)
        drawCircle(
            Brush.radialGradient(
                listOf(orb.color.copy(alpha = 0.10f), orb.color.copy(alpha = 0.22f), orb.color.copy(alpha = 0.45f)), c, r,
            ),
            r, c,
        )
        drawCircle(orb.color.copy(alpha = 0.8f), r, c, style = Stroke(r * 0.025f))
        drawCircle(Color.White.copy(alpha = 0.5f), r * 0.07f, Offset(c.x - r * 0.6f, c.y - r * 0.62f))
    }
}

@RequiresApi(33)
@Composable
private fun RainWindowShader(
    shader: RuntimeShader,
    still: Painter,
    modifier: Modifier,
    playing: Boolean,
    flash: Animatable<Float, *>,
    dim: Float,
    quality: Float,
    fps: Int,
    orb: (() -> Orb?)?,
) {
    val brush = remember(shader) { ShaderBrush(shader) }
    var time by remember { mutableFloatStateOf(0f) }
    val rain by animateFloatAsState(if (playing) 0.85f else 0.4f, tween(4000), label = "rain")
    LaunchedEffect(fps) {
        val frameNs = 1_000_000_000L / fps.coerceIn(5, 60) - 2_000_000L
        var start = 0L
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (start == 0L) start = now
                if (now - last >= frameNs) {
                    last = now
                    time = ((now - start) / 1e9).toFloat() % 3000f
                }
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        // rendered small into its own layer and scaled up: a quarter to half of the pixels to shade
        val q = quality.coerceIn(0.3f, 1f)
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val sw = (wPx * q).toInt().coerceAtLeast(1)
        val sh = (hPx * q).toInt().coerceAtLeast(1)
        Canvas(
            Modifier.align(Alignment.TopStart)
                .size(with(density) { sw.toDp() }, with(density) { sh.toDp() })
                .graphicsLayer {
                    scaleX = wPx / sw
                    scaleY = hPx / sh
                    transformOrigin = TransformOrigin(0f, 0f)
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        ) {
            val o = orb?.invoke()
            if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                // shaders need the GPU (a software canvas would throw): the painted still instead
                drawStill(still, flash.value, dim, o)
                return@Canvas
            }
            shader.setFloatUniform("iResolution", size.width, size.height)
            shader.setFloatUniform("iTime", time + 40f)
            shader.setFloatUniform("rainAmount", rain)
            shader.setFloatUniform("flash", flash.value)
            shader.setFloatUniform("fogAmount", 1f)
            if (o != null) {
                shader.setFloatUniform("orbCenter", o.x, o.y)
                shader.setFloatUniform("orbRadius", o.radius)
                shader.setFloatUniform("orbTint", o.color.red, o.color.green, o.color.blue)
            } else {
                shader.setFloatUniform("orbRadius", 0f)
                shader.setFloatUniform("orbCenter", 0.5f, 0.5f)
                shader.setFloatUniform("orbTint", 0f, 0f, 0f)
            }
            drawRect(brush)
            if (dim > 0f) drawRect(Color(0xFF04070D).copy(alpha = dim.coerceIn(0f, 1f)))
        }
    }
}

private const val RAIN_WINDOW_AGSL = """
uniform float2 iResolution;
uniform float iTime;
uniform float rainAmount;
uniform float flash;
uniform float fogAmount;
// the breathing drop: centre (0..1 of the screen), radius (part of the shorter side, 0 = none), colour
uniform float2 orbCenter;
uniform float orbRadius;
uniform float3 orbTint;

float h11(float p) { p = fract(p * 0.1031); p *= p + 33.33; p *= p + p; return fract(p); }
float h21(float2 p) { float3 p3 = fract(float3(p.xyx) * 0.1031); p3 += dot(p3, p3.yzx + 33.33); return fract((p3.x + p3.y) * p3.z); }

// The night behind the glass: deep blue sky, a warm glow at the horizon, lights of a sleeping town.
// blur 0 = seen sharp through a drop, 1 = through the fogged glass.
float3 scene(float2 q, float blur, float aspect) {
    float3 c = mix(float3(0.030, 0.050, 0.105), float3(0.060, 0.085, 0.165), smoothstep(0.0, 0.62, q.y));
    c = mix(c, float3(0.018, 0.026, 0.050), smoothstep(0.70, 1.0, q.y));
    float hz = (q.y - 0.64) * 5.5;
    c += float3(0.16, 0.10, 0.12) * exp(-hz * hz) * 0.55;
    // the moon behind thin clouds
    float2 md = q - float2(0.78, 0.13);
    md.x *= aspect;
    float mr = length(md);
    c += float3(0.85, 0.82, 0.75) * (1.0 - smoothstep(mix(0.014, 0.030, blur), mix(0.019, 0.075, blur), mr)) * mix(0.9, 0.25, blur);
    c += float3(0.30, 0.34, 0.45) * exp(-mr * 7.0) * 0.30;
    for (int i = 0; i < 18; i++) {
        float fi = float(i);
        float hy = h11(fi * 7.31 + 1.7);
        float2 p = float2(h11(fi * 3.17 + 0.5), 0.30 + 0.66 * sqrt(hy));
        p.x += sin(iTime * 0.04 + fi * 1.3) * 0.006;
        float size = 0.35 + h11(fi * 5.9 + 2.2);
        float r = mix(0.004, 0.050, blur) * size;
        float2 d = q - p;
        d.x *= aspect;
        float dist = length(d);
        float disc = 1.0 - smoothstep(r * mix(0.35, 0.80, blur), r, dist);
        float3 lc = h11(fi * 9.7 + 4.4) > 0.5 ? float3(1.0, 0.60, 0.26) : float3(0.40, 0.66, 1.0);
        if (h11(fi * 2.3 + 8.8) > 0.85) lc = float3(1.0, 0.35, 0.30);
        float energy = mix(2.2, 0.32, blur) * (0.35 + 0.65 * h11(fi * 6.1 + 3.3));
        // bokeh discs are a little brighter at the rim, like a real lens
        float rim = mix(1.0, 0.75 + 0.45 * smoothstep(r * 0.3, r, dist), blur);
        c += lc * disc * energy * rim * 0.5;
    }
    // rain falling outside, caught in the light
    float2 rq = float2(q.x * aspect * 90.0, q.y * 3.0);
    float col = floor(rq.x);
    float ph = fract(rq.y - iTime * (1.6 + h11(col) * 0.8) + h11(col * 1.7));
    float streak = smoothstep(0.08, 0.0, ph) * (1.0 - smoothstep(0.1, 0.45, abs(fract(rq.x) - 0.5)));
    c += float3(0.55, 0.65, 0.85) * streak * 0.05 * (1.0 - blur * 0.6) * rainAmount;
    return c;
}

// Small drops that cling to the glass; they appear and slowly evaporate.
// Returns normal.xy (drop surface), mask in z.
float3 clinging(float2 uv, float scale, float t) {
    float2 st = uv * scale;
    float2 id = floor(st);
    float2 f = fract(st) - 0.5;
    float h = h21(id);
    float2 c = (float2(h, h21(id + 11.3)) - 0.5) * 0.62;
    float r = (0.07 + 0.16 * h21(id + 3.7));
    float life = fract(t * (0.02 + 0.03 * h) + h21(id + 5.1));
    float vis = smoothstep(0.0, 0.08, life) * (1.0 - smoothstep(0.55, 1.0, life));
    vis *= step(0.30, h21(id + 7.7));
    r *= mix(0.55, 1.0, vis);
    float2 d = f - c;
    float m = (1.0 - smoothstep(r * 0.78, r, length(d))) * vis;
    return float3(d / r, m);
}

// Bigger drops running down: they stick, slip, wander a little sideways and leave a wet trail
// of tiny droplets. Returns normal.xy, mask, trail (wiped glass).
float4 running(float2 uv, float t) {
    float2 cell = float2(0.085, 0.62);
    float2 st = uv / cell;
    float cx = floor(st.x);
    float hc = h11(cx * 13.7 + 2.1);
    st.y += hc * 3.0;
    float2 id = float2(cx, floor(st.y));
    float2 f = fract(st) - float2(0.5, 0.0);
    float h = h21(id);
    float speed = 0.05 + 0.07 * h;
    float s = fract(t * speed + h * 7.3);
    // stick-slip: mostly slow, now and then a quick run
    float y = s - sin(s * 6.2832 * 3.0) / (6.2832 * 3.0) * 0.9;
    y = 0.08 + 0.84 * y;
    float x = sin(s * 15.0 + h * 40.0) * 0.12 + sin(s * 37.0 + h * 9.0) * 0.04 + (h21(id + 2.2) - 0.5) * 0.4;
    float2 d = (f - float2(x, y)) * cell;
    d.y *= (d.y < 0.0) ? 0.72 : 1.0;
    float R = 0.010 + 0.006 * h21(id + 4.4);
    float exists = step(1.0 - rainAmount * 0.85, h21(id + 9.1));
    float m = (1.0 - smoothstep(R * 0.80, R, length(d))) * exists;
    // trail above the drop
    float above = smoothstep(y, y - 0.02, f.y) * smoothstep(0.0, 0.25, f.y);
    float tx = abs(f.x - x) * cell.x;
    float trail = (1.0 - smoothstep(R * 0.4, R * 1.25, tx)) * above * exists;
    float ty = fract(f.y * 14.0 + h * 5.0) - 0.5;
    float2 td = float2((f.x - x) * cell.x, ty * cell.y / 14.0);
    float tr = R * 0.32 * smoothstep(y - 0.5, y, f.y);
    float tm = (1.0 - smoothstep(tr * 0.7, tr, length(td))) * above * exists * step(0.0005, tr);
    float2 n = d / R * m + clamp(td / max(tr, 0.0005), -1.0, 1.0) * tm * 0.5;
    return float4(n, max(m, tm * 0.8), trail * (0.4 + 0.6 * smoothstep(y - 0.6, y, f.y)));
}

half4 main(float2 fragCoord) {
    float aspect = iResolution.x / iResolution.y;
    float2 q = fragCoord / iResolution;
    float2 uv = fragCoord / iResolution.y;
    float t = iTime;
    float3 a = clinging(uv, 26.0, t);
    float3 b = clinging(uv + 0.37, 48.0, t * 1.3);
    b.z *= 0.75;
    float4 r = running(uv, t);
    float2 n = a.xy * a.z + b.xy * b.z * 0.8 + r.xy;
    float mask = clamp(a.z + b.z + r.z, 0.0, 1.0);
    float fog = fogAmount * (1.0 - mask) * (1.0 - 0.25 * clamp(r.w, 0.0, 1.0));
    // a drop is a tiny lens: it shows the world upside down and sharp
    float2 off = -n * float2(1.0 / aspect, 1.0) * 0.085;
    float3 c = scene(q + off, max(fog, mask * 0.5 * fogAmount), aspect);
    // a drop gathers light like a lens: what it shows is brighter than the misted glass around it
    c *= 1.0 + 0.45 * mask;
    // glass and drop shading
    float l = length(n);
    float spec = pow(clamp(dot(normalize(n + 0.0001), float2(-0.55, -0.75)), 0.0, 1.0), 6.0) * smoothstep(0.35, 0.95, l);
    // water catches the ambient light; a bright crescent at the bottom, a soft shadow at the top edge
    c += float3(0.030, 0.040, 0.065) * mask;
    c += float3(0.75, 0.82, 1.0) * spec * mask * 0.75;
    float edge = smoothstep(0.6, 1.0, l) * mask;
    c += float3(0.20, 0.24, 0.32) * edge * clamp(n.y, 0.0, 1.0) * 0.55;
    c *= 1.0 - 0.18 * edge * clamp(-n.y, 0.0, 1.0);
    // fogged glass: a faint milky veil
    c = mix(c, c + float3(0.025, 0.032, 0.05), fog * 0.6);
    // lightning lights up the whole sky behind the glass
    c += float3(0.55, 0.60, 0.80) * flash * (0.35 + 0.65 * (1.0 - q.y)) * (0.7 + 0.3 * fog);
    // the breathing drop: a big lens of water on the glass, lit from inside by the colour of the breath
    if (orbRadius > 0.0) {
        float R = orbRadius * min(iResolution.x, iResolution.y);
        float2 od = (fragCoord - orbCenter * iResolution) / R;
        float rr = length(od);
        float aa = 1.5 / R;
        if (rr < 1.0 + aa) {
            float z = sqrt(max(1.0 - rr * rr, 0.0));
            // inside: the world upside down and sharp, gathered and brightened by the lens
            float2 sq = orbCenter - od * (R / iResolution) * 0.75;
            float3 inner = scene(sq, 0.12, aspect) * 1.5;
            inner += orbTint * (0.10 + 0.55 * (1.0 - z) * (1.0 - z));
            inner += orbTint * 0.10 * z;
            // light gathers at the bottom of a drop
            inner += orbTint * 0.30 * smoothstep(-0.1, 0.9, od.y) * z;
            float3 nrm = float3(od, z);
            float spec = pow(max(dot(nrm, normalize(float3(-0.45, -0.6, 0.66))), 0.0), 48.0);
            inner += float3(1.0, 1.0, 1.0) * spec * 0.9;
            inner += float3(0.9, 0.95, 1.0) * pow(max(dot(nrm, normalize(float3(0.4, 0.7, 0.6))), 0.0), 12.0) * 0.12;
            float ring = smoothstep(0.90, 0.995, rr) * (1.0 - smoothstep(1.0 - aa, 1.0 + aa, rr));
            inner += orbTint * ring * 0.55;
            c = mix(inner, c, smoothstep(1.0 - aa, 1.0 + aa, rr));
        }
        float ox = max(rr - 1.0, 0.0);
        c += orbTint * exp(-ox * 3.2) * 0.22 * step(1.0, rr);
    }
    // vignette
    float2 v = q - 0.5;
    c *= 1.0 - 0.55 * dot(v, v);
    return half4(c, 1.0);
}
"""
