package com.fastsearch.icons

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.WorkerThread
import androidx.core.graphics.createBitmap

/**
 * Draws an app's icon in the theme's colours (Android 13+), the way PocketLauncher's IconRenderer draws its themed
 * icons: a square bitmap [size] wide, cut to the device's own adaptive-icon shape, the shape the results have always
 * shown icons in.
 * - An adaptive icon with a monochrome layer is drawn as that layer, with its bleed, tinted with the theme's
 *   on-primary-container colour ([ThemedIconStyle.ink]) on its primary container ([ThemedIconStyle.plate]).
 * - With All apps, an icon without one gets a generated one that sits next to the real ones: a glyph from its own
 *   artwork (the adaptive foreground, or the legacy drawable; core [themedGlyph]) in the ink on the plate, its longer
 *   side two thirds of the icon ([GLYPH_FRACTION]), like a real monochrome layer's artwork. Artwork with no usable
 *   contrast is drawn as a [duotone] in the same two colours instead.
 * - Otherwise (Apps that support it, for an app that doesn't) there is nothing to draw: [render] gives null and the
 *   icon keeps its own colours.
 *
 * Thread-safe: every render has its own bitmaps, paints and outline.
 */
class ThemedIconRenderer {

    @WorkerThread
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun render(drawable: Drawable, style: ThemedIconStyle, size: Int): Bitmap? {
        val monochrome = (drawable as? AdaptiveIconDrawable)?.monochrome
        val generated = style.mode == ThemedIconMode.ALL
        if (!style.isOn || monochrome == null && !generated) return null
        val outline = deviceShape(size)
        val out = createBitmap(size, size)
        val canvas = Canvas(out)
        when {
            drawable is AdaptiveIconDrawable && monochrome != null -> drawShaped(canvas, outline, drawMonochrome(monochrome, style, size))
            drawable is AdaptiveIconDrawable -> drawShaped(canvas, outline, generatedFromLayers(drawable, style, size))
            else -> drawGeneratedLegacy(canvas, outline, drawable, style, size)
        }
        return out
    }

    /** [layers] (a square the icon's size) drawn through the shape's [outline], antialiased; [layers] is recycled. */
    private fun drawShaped(canvas: Canvas, outline: Path, layers: Bitmap) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = BitmapShader(layers, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        canvas.drawPath(outline, paint)
        layers.recycle()
    }

    /** The adaptive icon's layers, unmasked, with their bleed: each layer's bounds reach a quarter beyond each side. */
    private fun drawLayers(icon: AdaptiveIconDrawable, size: Int): Bitmap {
        val layers = createBitmap(size, size)
        val canvas = Canvas(layers)
        icon.background?.let { drawWithBleed(it, canvas, size) }
        icon.foreground?.let { drawWithBleed(it, canvas, size) }
        return layers
    }

    /** The monochrome layer, with its bleed, tinted on-primary-container on the primary container. */
    private fun drawMonochrome(monochrome: Drawable, style: ThemedIconStyle, size: Int): Bitmap {
        val layers = createBitmap(size, size)
        val canvas = Canvas(layers)
        canvas.drawColor(style.plate)
        monochrome.mutate()
        monochrome.colorFilter = PorterDuffColorFilter(style.ink, PorterDuff.Mode.SRC_IN)
        drawWithBleed(monochrome, canvas, size)
        return layers
    }

    /** [layer] drawn as an adaptive icon draws its layers: half as large again as the icon, centred. */
    private fun drawWithBleed(layer: Drawable, canvas: Canvas, size: Int) {
        val bleed = size / 4
        layer.setBounds(-bleed, -bleed, size + bleed, size + bleed)
        layer.draw(canvas)
    }

    /**
     * A generated themed icon for an adaptive icon without a monochrome layer: a glyph from its foreground on the
     * primary container, or, with no usable contrast there, the whole icon as a duotone.
     */
    private fun generatedFromLayers(icon: AdaptiveIconDrawable, style: ThemedIconStyle, size: Int): Bitmap {
        val foreground = createBitmap(size, size)
        icon.foreground?.let { drawWithBleed(it, Canvas(foreground), size) }
        val artwork = themedGlyph(foreground.pixels(), size, size)
        foreground.recycle()
        if (artwork is ThemedArtwork.Glyph) return glyphOnPlate(artwork, style, size)
        val layers = drawLayers(icon, size)
        layers.setPixels(duotone(layers.pixels(), style.plate, style.ink), 0, size, 0, 0, size, size)
        val plate = createBitmap(size, size)
        Canvas(plate).apply {
            drawColor(style.plate)
            drawBitmap(layers, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        layers.recycle()
        return plate
    }

    /**
     * A generated themed icon for a legacy drawable: the glyph from its artwork (its transparent margins left out) on a
     * primary-container plate of the shape, or, with no usable contrast, the drawable as a duotone on that plate.
     */
    private fun drawGeneratedLegacy(canvas: Canvas, outline: Path, drawable: Drawable, style: ThemedIconStyle, size: Int) {
        val content = legacyContent(drawable, size)
        val pixels = content.pixels()
        when (val artwork = themedGlyph(pixels, size, size)) {
            is ThemedArtwork.Glyph -> drawShaped(canvas, outline, glyphOnPlate(artwork, style, size))
            ThemedArtwork.Duotone -> {
                canvas.drawPath(outline, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.plate })
                content.setPixels(duotone(pixels, style.plate, style.ink), 0, size, 0, 0, size, size)
                drawTrimmed(canvas, content, pixels, size)
            }
        }
        content.recycle()
    }

    /** [glyph] tinted on-primary-container, its inked part scaled into the safe zone, on a primary-container square. */
    private fun glyphOnPlate(glyph: ThemedArtwork.Glyph, style: ThemedIconStyle, size: Int): Bitmap {
        val plate = createBitmap(size, size)
        val canvas = Canvas(plate)
        canvas.drawColor(style.plate)
        val ink = createBitmap(glyph.width, glyph.height)
        ink.setPixels(glyph.tinted(style.ink), 0, glyph.width, 0, 0, glyph.width, glyph.height)
        legacyContentRect(glyph.left, glyph.top, glyph.right, glyph.bottom, size, GLYPH_FRACTION)?.let { target ->
            canvas.drawBitmap(
                ink,
                Rect(glyph.left, glyph.top, glyph.right, glyph.bottom),
                RectF(target[0], target[1], target[2], target[3]),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
        }
        ink.recycle()
        return plate
    }

    /**
     * The device's adaptive-icon mask at [size] × [size]: the shape the platform cuts every other icon in the results
     * to, so themed and unthemed icons share it. Asked for on every render, so a new system icon shape is followed.
     */
    private fun deviceShape(size: Int): Path {
        val probe = AdaptiveIconDrawable(ColorDrawable(), ColorDrawable())
        probe.setBounds(0, 0, size, size)
        return Path(probe.iconMask)
    }

    /**
     * A legacy [drawable] drawn into a square [size] wide; one that isn't square is drawn at its own aspect, fitted
     * into the square, so it is never stretched.
     */
    private fun legacyContent(drawable: Drawable, size: Int): Bitmap {
        val content = createBitmap(size, size)
        val (left, top, right, bottom) = legacyBounds(drawable.intrinsicWidth, drawable.intrinsicHeight, size)
        drawable.setBounds(left, top, right, bottom)
        drawable.draw(Canvas(content))
        return content
    }

    /**
     * Draws [content]'s visible part (its transparent margins trimmed, as [pixels], the pixels it was drawn with, show
     * them) centred on the plate, its longer side [LEGACY_FRACTION] of it.
     */
    private fun drawTrimmed(canvas: Canvas, content: Bitmap, pixels: IntArray, size: Int) {
        val box = opaqueBounds(pixels, size, size)
        val target = box?.let { legacyContentRect(it[0], it[1], it[2], it[3], size, LEGACY_FRACTION) }
        if (box != null && target != null) {
            canvas.drawBitmap(
                content,
                Rect(box[0], box[1], box[2], box[3]),
                RectF(target[0], target[1], target[2], target[3]),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
        }
    }

    private fun Bitmap.pixels(): IntArray = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private companion object {
        /** How much of the plate a legacy icon's visible part spans, on its longer side (Launcher3 uses about 70 %). */
        const val LEGACY_FRACTION = 0.7f
    }
}
