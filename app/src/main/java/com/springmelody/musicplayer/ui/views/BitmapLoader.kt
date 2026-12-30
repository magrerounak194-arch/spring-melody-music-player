package com.springmelody.musicplayer.ui.views

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.LruCache
import androidx.palette.graphics.Palette
import com.springmelody.musicplayer.R
import com.springmelody.musicplayer.data.Song

object BitmapLoader {
    private val cache = LruCache<String, Bitmap>(24)
    private val blurCache = LruCache<String, Bitmap>(12)
    private val colorCache = mutableMapOf<String, Pair<Int, Int>>()

    fun getSongArt(context: Context, song: Song?, reqSize: Int = 512): Bitmap {
        val key = song?.let { "${it.id}_$reqSize" } ?: "default_$reqSize"
        cache.get(key)?.let { return it }

        val raw = runCatching {
            when {
                song == null -> BitmapFactory.decodeResource(context.resources, R.drawable.cover_spring_couple)
                song.artResId != 0 -> decodeSampledRes(context, song.artResId, reqSize)
                !song.artUri.isNullOrEmpty() -> decodeSampledUri(context, Uri.parse(song.artUri), reqSize)
                else -> null
            }
        }.getOrNull() ?: decodeSampledRes(context, R.drawable.cover_spring_couple, reqSize)

        cache.put(key, raw)
        return raw
    }

    fun getBlurredArt(context: Context, key: String, source: Bitmap): Bitmap {
        blurCache.get(key)?.let { return it }
        val small = Bitmap.createScaledBitmap(source, 90, 140, true)
        val blurred = fastBlur(small, 14)
        blurCache.put(key, blurred)
        return blurred
    }

    fun getCustomBg(context: Context, uriStr: String): Bitmap? {
        cache.get("custom_bg_$uriStr")?.let { return it }
        val bmp = runCatching { decodeSampledUri(context, Uri.parse(uriStr), 1080) }.getOrNull()
        if (bmp != null) cache.put("custom_bg_$uriStr", bmp)
        return bmp
    }

    fun getResBitmap(context: Context, resId: Int, reqSize: Int = 1080): Bitmap {
        val key = "res_${resId}_$reqSize"
        cache.get(key)?.let { return it }
        val bmp = decodeSampledRes(context, resId, reqSize)
        cache.put(key, bmp)
        return bmp
    }

    fun extractColors(key: String, bitmap: Bitmap): Pair<Int, Int> {
        colorCache[key]?.let { return it }
        val p = Palette.from(bitmap).maximumColorCount(12).generate()
        val primary = p.getVibrantColor(p.getLightVibrantColor(Color.parseColor("#88E8FF")))
        val secondary = p.getMutedColor(p.getDarkVibrantColor(Color.parseColor("#FFA6C9")))
        val pair = brighten(primary, 0.25f) to secondary
        colorCache[key] = pair
        return pair
    }

    private fun brighten(color: Int, factor: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun decodeSampledRes(context: Context, resId: Int, reqSize: Int): Bitmap {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, opts)
        opts.inSampleSize = calcSampleSize(opts.outWidth, opts.outHeight, reqSize)
        opts.inJustDecodeBounds = false
        return BitmapFactory.decodeResource(context.resources, resId, opts)
            ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    private fun decodeSampledUri(context: Context, uri: Uri, reqSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calcSampleSize(bounds.outWidth, bounds.outHeight, reqSize)
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    private fun calcSampleSize(w: Int, h: Int, req: Int): Int {
        var sample = 1
        while (w / sample > req * 2 || h / sample > req * 2) sample *= 2
        return sample
    }

    // Fast stack blur on small downscaled bitmap for buttery 60fps ambient background blur
    fun fastBlur(sentBitmap: Bitmap, radius: Int): Bitmap {
        val bitmap = sentBitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (radius < 1) return bitmap
        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)
        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1
        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(maxOf(w, h))
        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum) { it / divsum }
        val stack = Array(div) { IntArray(3) }
        val r1 = radius + 1
        var yw = 0
        var yi = 0
        for (y in 0 until h) {
            var rinsum = 0; var ginsum = 0; var binsum = 0
            var routsum = 0; var goutsum = 0; var boutsum = 0
            var rsum = 0; var gsum = 0; var bsum = 0
            for (i in -radius..radius) {
                val p = pix[yi + minOf(wm, maxOf(i, 0))]
                val sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                val rbs = r1 - kotlin.math.abs(i)
                rsum += sir[0] * rbs; gsum += sir[1] * rbs; bsum += sir[2] * rbs
                if (i > 0) { rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2] }
                else { routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2] }
            }
            var stackpointer = radius
            for (x in 0 until w) {
                r[yi] = dv[rsum]; g[yi] = dv[gsum]; b[yi] = dv[bsum]
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum
                val stackstart = stackpointer - radius + div
                val sir = stack[stackstart % div]
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2]
                if (y == 0) vmin[x] = minOf(x + radius + 1, wm)
                val p = pix[yw + vmin[x]]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                rsum += rinsum; gsum += ginsum; bsum += binsum
                stackpointer = (stackpointer + 1) % div
                val sir2 = stack[stackpointer]
                routsum += sir2[0]; goutsum += sir2[1]; boutsum += sir2[2]
                rinsum -= sir2[0]; ginsum -= sir2[1]; binsum -= sir2[2]
                yi++
            }
            yw += w
        }
        for (x in 0 until w) {
            var rinsum = 0; var ginsum = 0; var binsum = 0
            var routsum = 0; var goutsum = 0; var boutsum = 0
            var rsum = 0; var gsum = 0; var bsum = 0
            var yp = -radius * w
            for (i in -radius..radius) {
                yi = maxOf(0, yp) + x
                val sir = stack[i + radius]
                sir[0] = r[yi]; sir[1] = g[yi]; sir[2] = b[yi]
                val rbs = r1 - kotlin.math.abs(i)
                rsum += r[yi] * rbs; gsum += g[yi] * rbs; bsum += b[yi] * rbs
                if (i > 0) { rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2] }
                else { routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2] }
                if (i < hm) yp += w
            }
            yi = x
            var stackpointer = radius
            for (y in 0 until h) {
                pix[yi] = (0xff000000.toInt()) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum
                val stackstart = stackpointer - radius + div
                val sir = stack[stackstart % div]
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2]
                if (x == 0) vmin[y] = minOf(y + r1, hm) * w
                val p = x + vmin[y]
                sir[0] = r[p]; sir[1] = g[p]; sir[2] = b[p]
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                rsum += rinsum; gsum += ginsum; bsum += binsum
                stackpointer = (stackpointer + 1) % div
                val sir2 = stack[stackpointer]
                routsum += sir2[0]; goutsum += sir2[1]; boutsum += sir2[2]
                rinsum -= sir2[0]; ginsum -= sir2[1]; binsum -= sir2[2]
                yi += w
            }
        }
        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
        return bitmap
    }

    fun clearCache() {
        cache.evictAll()
        blurCache.evictAll()
        colorCache.clear()
    }
}
