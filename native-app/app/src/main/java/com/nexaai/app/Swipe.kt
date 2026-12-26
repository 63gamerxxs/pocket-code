package com.nexaai.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Lets a small card be flicked away sideways like a phone notification. It follows the finger, and a toast says "Hidden name". */
@Composable
fun Modifier.swipeAway(name: String, say: Boolean = true, onGone: () -> Unit): Modifier {
  val off = remember { Animatable(0f) }
  val scope = rememberCoroutineScope()
  var w by remember { mutableFloatStateOf(1f) }
  return this.onSizeChanged { w = it.width.toFloat().coerceAtLeast(1f) }
    .offset { IntOffset(off.value.roundToInt(), 0) }
    .graphicsLayer { alpha = (1f - abs(off.value) / w).coerceIn(0f, 1f) }
    .pointerInput(Unit) {
      detectHorizontalDragGestures(
        onDragEnd = {
          scope.launch {
            if (abs(off.value) > w * 0.28f) {
              off.animateTo(if (off.value > 0) w else -w, spring(1f, 300f))
              if (say) Holder.s?.notice = "Hidden $name"
              onGone()
            } else off.animateTo(0f, spring(1f, 300f))
          }
        },
        onDragCancel = { scope.launch { off.animateTo(0f, spring(1f, 300f)) } },
        onHorizontalDrag = { c, d -> c.consume(); scope.launch { off.snapTo(off.value + d) } }
      )
    }
}
