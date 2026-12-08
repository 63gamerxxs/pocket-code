package com.nexaai.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color

/** Reads the main colours of a picture and builds a matching accent and base colour. */
object Palette {
  /** Returns (accent, base) as ARGB ints, or null if the picture can't be read. */
  fun fromFile(f: java.io.File): Pair<Int, Int>? {
    val src = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 4 }) ?: return null
    val b = Bitmap.createScaledBitmap(src, 48, 48, true)
    val hsv = FloatArray(3)
    val hueW = FloatArray(12); val hueS = FloatArray(12); val hueV = FloatArray(12)
    var avgV = 0f; var n = 0
    for (x in 0 until 48) for (y in 0 until 48) {
      Color.colorToHSV(b.getPixel(x, y), hsv); avgV += hsv[2]; n++
      if (hsv[1] < 0.25f || hsv[2] < 0.2f) continue
      val k = (hsv[0] / 30f).toInt().coerceIn(0, 11); val w = hsv[1] * hsv[2]
      hueW[k] += w; hueS[k] += hsv[1] * w; hueV[k] += hsv[2] * w
    }
    avgV /= n
    val top = hueW.indices.maxByOrNull { hueW[it] } ?: 0
    val h = if (hueW[top] > 0f) (top * 30f + 15f) else 270f
    val s = if (hueW[top] > 0f) (hueS[top] / hueW[top]).coerceIn(0.45f, 0.85f) else 0.5f
    val dark = avgV < 0.6f
    // Base is a very deep (or very pale) version of the picture's hue, accent is a bright, saturated one that stays readable on it.
    val bg = Color.HSVToColor(floatArrayOf(h, if (dark) 0.35f else 0.12f, if (dark) 0.10f else 0.97f))
    val acc = Color.HSVToColor(floatArrayOf(h, s, if (dark) 0.95f else 0.55f))
    return acc to bg
  }
}
