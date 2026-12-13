package com.nexaai.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream

object Media {
  fun name(ctx: Context, u: Uri): String = try {
    ctx.contentResolver.query(u, null, null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null } ?: "file"
  } catch (e: Exception) { "file" }

  fun decode(ctx: Context, u: Uri, max: Int): Bitmap? {
    val cr = ctx.contentResolver
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
    var s = 1
    while (o.outWidth / s > max * 2 || o.outHeight / s > max * 2) s *= 2
    val b = cr.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) } ?: return null
    val m = maxOf(b.width, b.height)
    return if (m > max) Bitmap.createScaledBitmap(b, b.width * max / m, b.height * max / m, true) else b
  }

  fun dataUrl(ctx: Context, u: Uri): String? {
    val b = decode(ctx, u, 1024) ?: return null
    val out = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 80, out)
    return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
  }

  /** Plain text only, up to 60,000 characters. Returns null for binary files. */
  fun readText(ctx: Context, u: Uri): String? = try {
    ctx.contentResolver.openInputStream(u)?.bufferedReader()?.use {
      val buf = CharArray(60000); val n = it.read(buf)
      val t = String(buf, 0, maxOf(n, 0)); if (t.contains('\u0000')) null else t
    }
  } catch (e: Exception) { null }

}
