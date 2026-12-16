package com.nexaai.app

import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/** Works out what an unknown file is from its extension and its first bytes. Nothing is ever executed. */
object Sniff {
  val known = mapOf(
    "yml" to "YAML settings (plain text)", "yaml" to "YAML settings (plain text)", "toml" to "TOML settings (plain text)", "ini" to "INI settings (plain text)",
    "conf" to "Config file (plain text)", "cfg" to "Config file (plain text)", "properties" to "Java properties (plain text)", "log" to "Log file (plain text)",
    "env" to "Environment variables (plain text; may hold secrets)", "lock" to "Dependency lock file (plain text)", "mcmeta" to "Minecraft pack metadata (JSON)",
    "schem" to "Minecraft schematic (Sponge format, gzip NBT)", "schematic" to "Minecraft schematic (legacy MCEdit format, gzip NBT)", "litematic" to "Minecraft Litematica schematic (gzip NBT)", "nbt" to "Minecraft NBT data (usually gzip compressed)", "dat" to "Data file; in Minecraft this is NBT (usually gzip compressed)", "mca" to "Minecraft region file", "mcr" to "Minecraft region file",
    "sparkprofile" to "Spark profiler report from the Minecraft spark plugin. Binary data (not plain text). It is normally opened with the spark viewer at spark.lucko.me",
    "sparkheap" to "Spark heap summary from the Minecraft spark plugin (binary)", "sparkhealth" to "Spark health report from the Minecraft spark plugin (binary)",
    "hprof" to "Java heap dump", "sqlite" to "SQLite database", "sqlite3" to "SQLite database", "db" to "Database file (often SQLite)", "wasm" to "WebAssembly module",
    "class" to "Compiled Java class", "dex" to "Android Dalvik code", "so" to "Native shared library", "pem" to "Certificate or key in text form", "ttf" to "TrueType font", "otf" to "OpenType font",
    "woff" to "Web font", "woff2" to "Web font", "ico" to "Icon image", "psd" to "Photoshop document", "iso" to "Disc image", "pcap" to "Network capture", "bin" to "Raw binary data"
  )

  fun magic(b: ByteArray): String? {
    fun starts(vararg x: Int) = b.size >= x.size && x.indices.all { (b[it].toInt() and 0xff) == x[it] }
    fun ascii(at: Int, s: String) = b.size >= at + s.length && s.indices.all { b[at + it].toInt().toChar() == s[it] }
    return when {
      starts(0x1f, 0x8b) -> "gzip compressed data"
      starts(0x50, 0x4b, 3, 4) -> "ZIP archive (also jar, apk, docx, xlsx, pptx)"
      starts(0x37, 0x7a, 0xbc, 0xaf) -> "7-Zip archive"
      ascii(0, "Rar!") -> "RAR archive"
      starts(0x25, 0x50, 0x44, 0x46) -> "PDF document"
      starts(0x89, 0x50, 0x4e, 0x47) -> "PNG image"
      starts(0xff, 0xd8, 0xff) -> "JPEG image"
      ascii(0, "GIF8") -> "GIF image"
      ascii(0, "RIFF") -> "RIFF container (WAV, WebP or AVI)"
      ascii(0, "OggS") -> "Ogg audio or video"
      ascii(0, "ID3") -> "MP3 audio"
      ascii(4, "ftyp") -> "MP4 or MOV video or audio"
      starts(0x7f, 0x45, 0x4c, 0x46) -> "ELF program or library"
      starts(0xca, 0xfe, 0xba, 0xbe) -> "Java class file"
      ascii(0, "SQLite format 3") -> "SQLite database"
      starts(0x00, 0x61, 0x73, 0x6d) -> "WebAssembly module"
      ascii(0, "dex\n") -> "Android Dalvik executable"
      ascii(0, "<?xml") -> "XML text"
      ascii(0, "\u0089HDF") -> "HDF5 data"
      starts(0xfd, 0x37, 0x7a, 0x58, 0x5a) -> "XZ compressed data"
      ascii(0, "BZh") -> "bzip2 compressed data"
      starts(0x28, 0xb5, 0x2f, 0xfd) -> "Zstandard compressed data"
      else -> null
    }
  }

  private fun strings(b: ByteArray, n: Int): List<String> {
    val out = mutableListOf<String>(); val cur = StringBuilder()
    for (x in b) { val c = x.toInt().toChar(); if (c in ' '..'~') cur.append(c) else { if (cur.length >= 6) out.add(cur.toString().take(80)); cur.clear() }; if (out.size >= n) break }
    if (cur.length >= 6 && out.size < n) out.add(cur.toString().take(80))
    return out
  }

  fun describe(bytes: ByteArray, name: String, total: Long): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    val sb = StringBuilder("File: $name\nSize: $total bytes\n")
    if (ext.isNotEmpty()) sb.append("Extension: .$ext").append(known[ext]?.let { " - $it" } ?: " - not in my built-in list; research it").append('\n')
    val m = magic(bytes); if (m != null) sb.append("Detected from the first bytes: $m\n")
    val head = bytes.take(4096)
    val binary = head.any { it == 0.toByte() }
    sb.append(if (binary) "Content: binary\n" else "Content: looks like text\n")
    if (m != null && m.startsWith("gzip")) {
      try {
        val inner = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readNBytes(4096) }
        val innerBin = inner.any { it == 0.toByte() }
        sb.append("Inside the gzip: ${inner.size}+ bytes, ").append(if (innerBin) "binary" else "text").append('\n')
        if (inner.isNotEmpty() && inner[0].toInt() == 0x0a && innerBin) sb.append("It starts like Minecraft NBT data.\n")
        strings(inner, 10).takeIf { it.isNotEmpty() }?.let { sb.append("Readable strings inside: ").append(it.joinToString(" | ")).append('\n') }
      } catch (e: Exception) { sb.append("The gzip data could not be unpacked here.\n") }
    } else if (binary) {
      strings(bytes.copyOf(minOf(bytes.size, 65536)), 12).takeIf { it.isNotEmpty() }?.let { sb.append("Readable strings: ").append(it.joinToString(" | ")).append('\n') }
    }
    return sb.toString().trimEnd()
  }
}
