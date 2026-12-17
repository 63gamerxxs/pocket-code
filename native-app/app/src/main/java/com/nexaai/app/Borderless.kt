package com.nexaai.app

import androidx.compose.foundation.border as foundationBorder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The app draws no outlines. Hairlines (1dp or thinner) are dropped; surfaces separate by fill alone.
 * Thicker rings (radio, spinner) still draw, because they carry meaning.
 * Same-package extension wins over the foundation one, so every call site follows this without edits.
 */
fun Modifier.border(width: Dp, color: Color, shape: Shape): Modifier =
  if (width <= 1.dp) this else this.foundationBorder(width, color, shape)
