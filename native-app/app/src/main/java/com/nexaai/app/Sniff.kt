package com.nexaai.app

import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/** Works out what an unknown file is from its extension and its first bytes. Nothing is ever executed. */
object Sniff {
  val known = mapOf(
    "yml" to "YAML settings (plain text)", "yaml" to "YAML settings (plain text)", "toml" to "TOML settings (plain text)", "ini" to "INI settings (plain text)",
    "conf" to "Config file (plain text)", "cfg" to "Config file (plain text)", "properties" to "Java properties (plain text)", "log" to "Log file (plain text)",
    "env" to "Environment variables (plain text; may hold secrets)", "lock" to "Dependency lock file (plain text)", "mcmeta" to "Minecraft pack metadata (JSON)",
    "mcfunction" to "Minecraft function (plain text commands)", "mcpack" to "Minecraft resource or behavior pack (ZIP)", "mcaddon" to "Minecraft add-on bundle (ZIP)", "mcworld" to "Minecraft Bedrock world (ZIP)", "mctemplate" to "Minecraft world template (ZIP)", "mcstructure" to "Minecraft Bedrock structure (NBT)", "sk" to "Skript script for Minecraft servers (plain text)", "lang" to "Language strings (plain text)",
    "rbxl" to "Roblox place (binary)", "rbxlx" to "Roblox place (XML)", "rbxm" to "Roblox model (binary)", "rbxmx" to "Roblox model (XML)", "luau" to "Luau script (Roblox, plain text)", "lua" to "Lua script (plain text)",
    "unity" to "Unity scene (usually YAML text)", "prefab" to "Unity prefab (usually YAML text)", "unitypackage" to "Unity package (gzip tar)", "uasset" to "Unreal Engine asset (binary)", "umap" to "Unreal Engine level (binary)", "tscn" to "Godot scene (plain text)", "tres" to "Godot resource (plain text)", "gd" to "GDScript (plain text)", "pck" to "Godot packed resources",
    "blend" to "Blender file (binary)", "fbx" to "FBX 3D model", "dae" to "Collada 3D model (XML)", "3ds" to "3D Studio model", "ply" to "Polygon mesh", "vox" to "MagicaVoxel model", "usdz" to "USD 3D scene (ZIP)", "dwg" to "AutoCAD drawing", "dxf" to "CAD drawing exchange", "step" to "CAD STEP model", "stp" to "CAD STEP model", "3mf" to "3D printing model (ZIP)", "gcode" to "3D printer instructions (plain text)",
    "ipynb" to "Jupyter notebook (JSON)", "parquet" to "Parquet table (binary)", "feather" to "Feather table (binary)", "npy" to "NumPy array", "npz" to "NumPy arrays (ZIP)", "pkl" to "Python pickle (never open untrusted ones)", "h5" to "HDF5 data", "onnx" to "ONNX machine learning model", "safetensors" to "Model weights", "gguf" to "Quantized model weights",
    "ai" to "Adobe Illustrator file", "xd" to "Adobe XD file", "fig" to "Figma file", "sketch" to "Sketch file", "xcf" to "GIMP image", "kra" to "Krita image (ZIP)", "ora" to "OpenRaster image (ZIP)", "tga" to "Targa image", "tif" to "TIFF image", "tiff" to "TIFF image", "dds" to "DirectDraw texture", "exr" to "OpenEXR image", "hdr" to "HDR image", "svgz" to "Compressed SVG",
    "mid" to "MIDI music", "midi" to "MIDI music", "flac" to "FLAC audio", "opus" to "Opus audio", "wma" to "Windows audio", "aiff" to "AIFF audio", "mkv" to "Matroska video", "avi" to "AVI video", "wmv" to "Windows video", "flv" to "Flash video", "srt" to "Subtitles (plain text)", "vtt" to "Subtitles (plain text)", "ass" to "Subtitles (plain text)",
    "7z" to "7-Zip archive", "rar" to "RAR archive", "tar" to "Tar archive", "tgz" to "Gzip tar archive", "gz" to "Gzip compressed", "bz2" to "bzip2 compressed", "xz" to "XZ compressed", "zst" to "Zstandard compressed", "dmg" to "macOS disk image", "msi" to "Windows installer", "exe" to "Windows program (never run unknown ones)", "dll" to "Windows library", "deb" to "Debian package", "rpm" to "RPM package", "appimage" to "Linux app bundle", "apks" to "Android app bundle (ZIP)", "aab" to "Android app bundle (ZIP)", "xapk" to "Android app bundle (ZIP)",
    "epub" to "E-book (ZIP of HTML)", "mobi" to "Kindle e-book", "azw3" to "Kindle e-book", "djvu" to "DjVu document", "rtf" to "Rich text", "tex" to "LaTeX source (plain text)", "bib" to "BibTeX references (plain text)", "rst" to "reStructuredText (plain text)", "adoc" to "AsciiDoc (plain text)", "org" to "Org-mode notes (plain text)", "pages" to "Apple Pages document (ZIP)", "numbers" to "Apple Numbers (ZIP)", "key" to "Apple Keynote (ZIP)", "vsdx" to "Visio drawing (ZIP)", "mpp" to "Microsoft Project", "pub" to "Microsoft Publisher", "one" to "OneNote notebook",
    "glsl" to "Shader code (plain text)", "hlsl" to "Shader code (plain text)", "wgsl" to "Shader code (plain text)", "vert" to "Vertex shader (plain text)", "frag" to "Fragment shader (plain text)", "cmake" to "CMake build script (plain text)", "mk" to "Makefile (plain text)", "nix" to "Nix expression (plain text)", "tf" to "Terraform config (plain text)", "proto" to "Protocol Buffers schema (plain text)", "graphql" to "GraphQL schema (plain text)", "ics" to "Calendar events (plain text)", "vcf" to "Contacts card (plain text)", "kml" to "Map data (XML)", "gpx" to "GPS track (XML)", "geojson" to "Map data (JSON)", "shp" to "Shapefile map data", "mbtiles" to "Map tiles (SQLite)",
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
