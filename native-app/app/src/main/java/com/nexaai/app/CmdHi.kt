package com.nexaai.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.buildAnnotatedString

/** Colours slash commands (for example /exit or /swarm) wherever the person types or reads them. Only real commands are coloured. */
object CmdHi {
  private val re = Regex("(?<=^|\\s)/([A-Za-z0-9-]+)")

  private fun known(): Set<String> = try { (Cmds.every().map { it.name.lowercase() } + (Holder.s?.skills?.map { it.id.lowercase() } ?: emptyList()) + listOf("exit", "stop")).toSet() } catch (e: Exception) { setOf("exit", "stop") }

  fun annotate(text: String, color: Color): AnnotatedString {
    if (!text.contains('/')) return AnnotatedString(text)
    val k = known()
    return buildAnnotatedString {
      append(text)
      re.findAll(text).forEach { m -> if (m.groupValues[1].lowercase() in k) addStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1) }
    }
  }

  fun transform(color: Color) = VisualTransformation { t -> TransformedText(annotate(t.text, color), OffsetMapping.Identity) }
}
