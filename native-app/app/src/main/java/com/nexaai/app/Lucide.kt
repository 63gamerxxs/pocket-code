package com.nexaai.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Draws a Lucide icon by name (see LucideData.kt). */
@Composable
fun Lucide(name: String, tint: Color, size: Dp = 22.dp, modifier: Modifier = Modifier, stroke: Float = 2.15f) {
  val paths = remember(name) { (LucideSvg[name] ?: "").split("|").filter { it.isNotBlank() }.map { PathParser().parsePathString(it).toPath() } }
  Canvas(modifier.size(size)) {
    val s = this.size.width / 24f
    withTransform({ scale(s, s, pivot = Offset.Zero) }) {
      paths.forEach { drawPath(it, tint, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
  }
}
