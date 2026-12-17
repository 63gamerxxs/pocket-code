package com.nexaai.app

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.zip.GZIPInputStream

/** Reads Minecraft NBT (schematics, structures) so Nexa can show what is inside. It only reads; block data is counted, never kept. */
object Nbt {
  private class Arr(val kind: String, val len: Int)
  private var budget = 0

  private fun tag(d: DataInputStream, t: Int, depth: Int): Any? {
    if (depth > 24 || --budget < 0) throw IllegalStateException("too big")
    return when (t) {
      1 -> d.readByte().toInt(); 2 -> d.readShort().toInt(); 3 -> d.readInt(); 4 -> d.readLong(); 5 -> d.readFloat(); 6 -> d.readDouble()
      7 -> { val n = d.readInt(); d.skipNBytes(n.toLong()); Arr("bytes", n) }
      8 -> d.readUTF()
      9 -> { val et = d.readByte().toInt(); val n = d.readInt(); if (et == 0 || n <= 0) emptyList<Any?>() else if (n > 5_000_000) throw IllegalStateException("too big") else { val l = ArrayList<Any?>(); for (i in 0 until n) { val v = tag(d, et, depth + 1); if (i < 2000) l.add(v) }; l } }
      10 -> { val m = LinkedHashMap<String, Any?>(); while (true) { val k = d.readByte().toInt(); if (k == 0) break; val name = d.readUTF(); m[name] = tag(d, k, depth + 1) }; m }
      11 -> { val n = d.readInt(); d.skipNBytes(n * 4L); Arr("ints", n) }
      12 -> { val n = d.readInt(); d.skipNBytes(n * 8L); Arr("longs", n) }
      else -> throw IllegalStateException("bad tag")
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun map(x: Any?): Map<String, Any?>? = x as? Map<String, Any?>

  /** A readable summary, or null when the bytes are not NBT. */
  fun summary(bytes: ByteArray, name: String): String? {
    try {
      val raw = if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readNBytes(40_000_000) } else bytes
      val d = DataInputStream(ByteArrayInputStream(raw))
      if (d.readByte().toInt() != 10) return null
      d.readUTF(); budget = 3_000_000
      val top = map(tag(d, 10, 0)) ?: return null
      val root = map(top["Schematic"]) ?: top
      val sb = StringBuilder("Minecraft data (NBT), read from the file itself:\n\n")
      fun dims(m: Map<String, Any?>) { if (m["Width"] != null) sb.append("- Size: ${m["Width"]} wide, ${m["Height"]} tall, ${m["Length"]} long\n") }
      dims(root)
      root["Version"]?.let { sb.append("- Schematic version: $it\n") }
      (root["DataVersion"] ?: top["DataVersion"])?.let { sb.append("- Data version: $it (the game version it was saved in)\n") }
      val blocks = map(root["Blocks"])
      val pal = map(root["Palette"]) ?: map(blocks?.get("Palette"))
      if (pal != null) { sb.append("- Block types: ${pal.size}\n"); pal.keys.take(40).forEach { sb.append("  - ").append(it).append('\n') } }
      root["Materials"]?.let { sb.append("- Format: legacy .schematic (materials: $it)\n") }
      val meta = map(root["Metadata"]) ?: map(top["Metadata"])
      meta?.forEach { (k, v) -> if (v !is Map<*, *> && v !is Arr) sb.append("- $k: $v\n") else if (k == "EnclosingSize") map(v)?.let { sb.append("- Size: ${it["x"]} x ${it["y"]} x ${it["z"]}\n") } }
      map(top["Regions"])?.let { sb.append("- Regions: ${it.keys.joinToString()}\n") }
      if (sb.lines().size <= 3) sb.append("- Top-level entries: ${root.keys.take(30).joinToString()}\n")
      return sb.toString().trim()
    } catch (e: Exception) { return null }
  }
}
