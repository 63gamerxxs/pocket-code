package com.nexaai.app;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Writes real .xlsx workbooks: header row styling, frozen header, auto column widths, numbers and formulas. Pure Java. */
public final class XlsxWriter {
  public static final class Sheet { public String name = "Sheet"; public List<List<String>> rows = new ArrayList<>(); }

  private static String esc(String s) {
    StringBuilder b = new StringBuilder();
    for (char c : s.toCharArray()) {
      if (c == '&') b.append("&amp;"); else if (c == '<') b.append("&lt;"); else if (c == '>') b.append("&gt;"); else if (c == '"') b.append("&quot;");
      else if (c < 0x20 && c != '\n' && c != '\t') continue; else b.append(c);
    }
    return b.toString();
  }
  private static String col(int i) { StringBuilder s = new StringBuilder(); i++; while (i > 0) { int m = (i - 1) % 26; s.insert(0, (char) ('A' + m)); i = (i - 1) / 26; } return s.toString(); }
  private static boolean num(String s) { return s.matches("-?\\d{1,15}(\\.\\d+)?") && !(s.length() > 1 && s.startsWith("0") && !s.startsWith("0.")); }

  public static void write(File out, List<Sheet> sheets) throws IOException {
    if (sheets.isEmpty()) { Sheet s = new Sheet(); s.rows.add(new ArrayList<>()); sheets = Arrays.asList(s); }
    if (out.getAbsoluteFile().getParentFile() != null) out.getAbsoluteFile().getParentFile().mkdirs();
    String H = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
    try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))) {
      StringBuilder ct = new StringBuilder(H + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
      StringBuilder wb = new StringBuilder(H + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>");
      StringBuilder rel = new StringBuilder(H + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
      Set<String> used = new HashSet<>();
      int n = 0;
      for (Sheet sh : sheets) {
        n++;
        String nm = sh.name == null || sh.name.trim().isEmpty() ? "Sheet" + n : sh.name.replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
        if (nm.length() > 31) nm = nm.substring(0, 31);
        String base = nm; int k = 2; while (!used.add(nm.toLowerCase())) { nm = base.substring(0, Math.min(base.length(), 28)) + " " + k++; }
        ct.append("<Override PartName=\"/xl/worksheets/sheet" + n + ".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        wb.append("<sheet name=\"" + esc(nm) + "\" sheetId=\"" + n + "\" r:id=\"rId" + n + "\"/>");
        rel.append("<Relationship Id=\"rId" + n + "\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet" + n + ".xml\"/>");
        int cols = 0; for (List<String> r : sh.rows) cols = Math.max(cols, r.size());
        double[] wd = new double[Math.max(cols, 1)];
        for (List<String> r : sh.rows) for (int c = 0; c < r.size(); c++) { String v = r.get(c) == null ? "" : r.get(c); int len = 0; for (String line : v.split("\n")) len = Math.max(len, line.length()); wd[c] = Math.max(wd[c], Math.min(60, len + 2)); }
        StringBuilder s = new StringBuilder(H + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"" + (n == 1 ? " tabSelected=\"1\"" : "") + ">" + (sh.rows.size() > 1 ? "<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>" : "") + "</sheetView></sheetViews><sheetFormatPr defaultRowHeight=\"15\"/>");
        if (cols > 0) { s.append("<cols>"); for (int c = 0; c < cols; c++) s.append("<col min=\"" + (c + 1) + "\" max=\"" + (c + 1) + "\" width=\"" + Math.max(8, wd[c]) + "\" customWidth=\"1\"/>"); s.append("</cols>"); }
        s.append("<sheetData>");
        for (int r = 0; r < sh.rows.size(); r++) {
          s.append("<row r=\"" + (r + 1) + "\">");
          List<String> row = sh.rows.get(r);
          for (int c = 0; c < row.size(); c++) {
            String v = row.get(c) == null ? "" : row.get(c); String ref = col(c) + (r + 1); String st = r == 0 && sh.rows.size() > 1 ? " s=\"1\"" : "";
            if (v.isEmpty()) continue;
            if (v.startsWith("=") && v.length() > 1) s.append("<c r=\"" + ref + "\"" + st + "><f>" + esc(v.substring(1)) + "</f></c>");
            else if (num(v)) s.append("<c r=\"" + ref + "\"" + st + "><v>" + v + "</v></c>");
            else s.append("<c r=\"" + ref + "\"" + st + " t=\"inlineStr\"><is><t xml:space=\"preserve\">" + esc(v) + "</t></is></c>");
          }
          s.append("</row>");
        }
        s.append("</sheetData></worksheet>");
        z.putNextEntry(new ZipEntry("xl/worksheets/sheet" + n + ".xml")); z.write(s.toString().getBytes("UTF-8")); z.closeEntry();
      }
      ct.append("</Types>"); wb.append("</sheets></workbook>"); rel.append("<Relationship Id=\"rId" + (n + 1) + "\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>");
      String styles = H + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font></fonts><fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF5B3DF5\"/><bgColor indexed=\"64\"/></patternFill></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/></cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>";
      String root = H + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>";
      String[][] fixed = {{"[Content_Types].xml", ct.toString()}, {"_rels/.rels", root}, {"xl/workbook.xml", wb.toString()}, {"xl/_rels/workbook.xml.rels", rel.toString()}, {"xl/styles.xml", styles}};
      for (String[] f : fixed) { z.putNextEntry(new ZipEntry(f[0])); z.write(f[1].getBytes("UTF-8")); z.closeEntry(); }
    }
  }
}
