package com.nexaai.app;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Builds real, designed .pptx files on top of a valid template. Pure Java so it can be tested off the phone. */
public final class PptxWriter {
  public static final class Img { public byte[] data; public String ext = "png"; public int w = 1, h = 1; }
  public static final class Slide {
    public String layout = "", title = "", subtitle = "", body = "", quote = "", author = "";
    public List<String> bullets = new ArrayList<>();
    public List<String[]> cards = new ArrayList<>();
    public Img image;
  }

  private static final long W = 12192000L, H = 6858000L;
  private static final Map<String, String[]> THEMES = new HashMap<>(); // bg, surface, text, muted, accent
  static {
    THEMES.put("midnight", new String[]{"0F1020", "1B1D33", "F5F5FA", "A0A3BD", "7C5CFF"});
    THEMES.put("light", new String[]{"FFFFFF", "F3F4F8", "14151F", "6B6F85", "5B3DF5"});
    THEMES.put("ocean", new String[]{"0B1F2A", "12303F", "EAF6FB", "8FB3C4", "22C3E6"});
    THEMES.put("sunset", new String[]{"1D1013", "2B181C", "FFF3EE", "C9A39A", "FF7A45"});
    THEMES.put("forest", new String[]{"0E1B14", "16291E", "EAF7EF", "93B8A2", "3DDC84"});
    THEMES.put("paper", new String[]{"F7F3EC", "EDE6D8", "211C14", "7A6F5C", "B4532A"});
  }
  public static Set<String> themes() { return THEMES.keySet(); }

  private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }
  private static int ids;

  private static String run(String t, int sz, boolean bold, boolean italic, String color) {
    return "<a:r><a:rPr lang=\"en-US\" sz=\"" + sz + "\" b=\"" + (bold ? 1 : 0) + "\" i=\"" + (italic ? 1 : 0) + "\" dirty=\"0\"><a:solidFill><a:srgbClr val=\"" + color + "\"/></a:solidFill></a:rPr><a:t>" + esc(t) + "</a:t></a:r>";
  }
  private static String para(String t, int sz, boolean bold, boolean italic, String color, String algn, int spcBef) {
    return "<a:p><a:pPr algn=\"" + algn + "\"><a:spcBef><a:spcPts val=\"" + spcBef + "\"/></a:spcBef></a:pPr>" + run(t, sz, bold, italic, color) + "</a:p>";
  }
  private static String bullet(String t, int sz, String color, String accent) {
    return "<a:p><a:pPr marL=\"342900\" indent=\"-342900\"><a:spcBef><a:spcPts val=\"1000\"/></a:spcBef><a:buClr><a:srgbClr val=\"" + accent + "\"/></a:buClr><a:buFont typeface=\"Arial\"/><a:buChar char=\"&#8226;\"/></a:pPr>" + run(t, sz, false, false, color) + "</a:p>";
  }
  private static String geom(String g) {
    return g.equals("roundRect") ? "<a:prstGeom prst=\"roundRect\"><a:avLst><a:gd name=\"adj\" fmla=\"val 7000\"/></a:avLst></a:prstGeom>" : "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>";
  }
  private static String fill(String hex, int alpha) {
    if (hex == null) return "<a:noFill/>";
    return "<a:solidFill><a:srgbClr val=\"" + hex + "\">" + (alpha < 100 ? "<a:alpha val=\"" + alpha * 1000 + "\"/>" : "") + "</a:srgbClr></a:solidFill>";
  }
  private static String shape(String name, long x, long y, long w, long h, String g, String fillHex, int alpha, String paras, String anchor, long inset) {
    int id = ++ids;
    String body = paras.isEmpty() ? "<p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></p:txBody>"
      : "<p:txBody><a:bodyPr wrap=\"square\" lIns=\"" + inset + "\" tIns=\"" + inset + "\" rIns=\"" + inset + "\" bIns=\"" + inset + "\" anchor=\"" + anchor + "\" rtlCol=\"0\"><a:normAutofit/></a:bodyPr><a:lstStyle/>" + paras + "</p:txBody>";
    return "<p:sp><p:nvSpPr><p:cNvPr id=\"" + id + "\" name=\"" + name + " " + id + "\"/><p:cNvSpPr" + (paras.isEmpty() ? "" : " txBox=\"1\"") + "/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"" + x + "\" y=\"" + y + "\"/><a:ext cx=\"" + w + "\" cy=\"" + h + "\"/></a:xfrm>" + geom(g) + fill(fillHex, alpha) + "<a:ln><a:noFill/></a:ln></p:spPr>" + body + "</p:sp>";
  }
  private static String pic(String rid, Img im, long x, long y, long w, long h, String g) {
    int id = ++ids;
    double ta = (double) w / h, ia = (double) im.w / im.h;
    long l = 0, t = 0;
    if (ia > ta) l = Math.round((1 - ta / ia) / 2 * 100000); else t = Math.round((1 - ia / ta) / 2 * 100000);
    return "<p:pic><p:nvPicPr><p:cNvPr id=\"" + id + "\" name=\"Picture " + id + "\"/><p:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></p:cNvPicPr><p:nvPr/></p:nvPicPr><p:blipFill><a:blip r:embed=\"" + rid + "\"/><a:srcRect l=\"" + l + "\" t=\"" + t + "\" r=\"" + l + "\" b=\"" + t + "\"/><a:stretch><a:fillRect/></a:stretch></p:blipFill><p:spPr><a:xfrm><a:off x=\"" + x + "\" y=\"" + y + "\"/><a:ext cx=\"" + w + "\" cy=\"" + h + "\"/></a:xfrm>" + geom(g) + "</p:spPr></p:pic>";
  }
  private static int titleSize(String t, int big) { int n = t.length(); return n > 70 ? big - 1600 : n > 45 ? big - 800 : big; }
  private static int bulletSize(Slide s, boolean narrow) {
    int chars = 0; for (String b : s.bullets) chars += b.length();
    int sz = s.bullets.size() <= 3 && chars < 160 ? 2600 : s.bullets.size() <= 5 && chars < 300 ? 2200 : 1800;
    return narrow ? Math.min(sz, 2000) : sz;
  }

  private static String slideXml(Slide s, int index, int total, String[] c, String imgRid) {
    ids = 1;
    String bg = c[0], surf = c[1], tx = c[2], mu = c[3], ac = c[4];
    String layout = s.layout.isEmpty() ? (index == 1 ? "title" : !s.quote.isEmpty() ? "quote" : !s.cards.isEmpty() ? "cards" : (s.image != null && s.bullets.isEmpty() && s.body.isEmpty()) ? "image" : "bullets") : s.layout;
    StringBuilder sp = new StringBuilder();
    String bgFill = bg;
    boolean showNum = true;
    switch (layout) {
      case "title": {
        boolean im = s.image != null && imgRid != null;
        if (im) sp.append(pic(imgRid, s.image, 7000000L, 0, W - 7000000L, H, "rect"));
        long tw = im ? 5800000L : 10200000L;
        sp.append(shape("Accent", 900000, 3950000, 1200000, 70000, "rect", ac, 100, "", "t", 0));
        sp.append(shape("Title", 900000, 1500000, tw, 2300000, "rect", null, 100, para(s.title, titleSize(s.title, 5400), true, false, tx, "l", 0), "b", 0));
        if (!s.subtitle.isEmpty()) sp.append(shape("Subtitle", 900000, 4200000, tw, 1300000, "rect", null, 100, para(s.subtitle, 2400, false, false, mu, "l", 0), "t", 0));
        showNum = false; break;
      }
      case "section": {
        bgFill = ac;
        sp.append(shape("Title", 900000, 2200000, 10200000, 2000000, "rect", null, 100, para(s.title, titleSize(s.title, 6000), true, false, "FFFFFF", "l", 0), "ctr", 0));
        if (!s.subtitle.isEmpty()) sp.append(shape("Subtitle", 900000, 4300000, 10200000, 900000, "rect", null, 100, para(s.subtitle, 2400, false, false, "FFFFFF", "l", 0), "t", 0));
        break;
      }
      case "image": {
        if (s.image != null && imgRid != null) sp.append(pic(imgRid, s.image, 0, 0, W, H, "rect"));
        sp.append(shape("Shade", 0, 3600000, W, H - 3600000, "rect", "000000", 62, "", "t", 0));
        sp.append(shape("Title", 700000, 4150000, 10800000, 1400000, "rect", null, 100, para(s.title, titleSize(s.title, 4400), true, false, "FFFFFF", "l", 0), "b", 0));
        if (!s.subtitle.isEmpty()) sp.append(shape("Subtitle", 700000, 5600000, 10800000, 700000, "rect", null, 100, para(s.subtitle, 2000, false, false, "E6E6EE", "l", 0), "t", 0));
        showNum = false; break;
      }
      case "quote": {
        bgFill = surf;
        sp.append(shape("Mark", 900000, 500000, 2000000, 1500000, "rect", null, 100, para("“", 12000, true, false, ac, "l", 0), "t", 0));
        sp.append(shape("Quote", 1300000, 1700000, 9600000, 3000000, "rect", null, 100, para(s.quote, s.quote.length() > 140 ? 2800 : 3600, false, true, tx, "l", 0), "ctr", 0));
        if (!s.author.isEmpty()) sp.append(shape("Author", 1300000, 4900000, 9600000, 600000, "rect", null, 100, para(s.author, 2000, true, false, mu, "l", 0), "t", 0));
        break;
      }
      case "cards": {
        sp.append(shape("Title", 700000, 420000, 10800000, 900000, "rect", null, 100, para(s.title, titleSize(s.title, 3400), true, false, tx, "l", 0), "ctr", 0));
        sp.append(shape("Accent", 700000, 1380000, 900000, 56000, "rect", ac, 100, "", "t", 0));
        int n = Math.min(4, s.cards.size()); long gap = 280000L; long cw = (10800000L - gap * (n - 1)) / Math.max(n, 1);
        for (int k = 0; k < n; k++) {
          long x = 700000L + k * (cw + gap);
          String[] cd = s.cards.get(k);
          String p = para(cd[0], 2200, true, false, ac, "l", 0) + (cd.length > 1 ? para(cd[1], 1700, false, false, tx, "l", 900) : "");
          sp.append(shape("Card", x, 1800000, cw, 4000000, "roundRect", surf, 100, p, "t", 228600));
        }
        break;
      }
      default: { // bullets
        boolean im = s.image != null && imgRid != null;
        long bw = im ? 5900000L : 10800000L;
        sp.append(shape("Title", 700000, 420000, 10800000, 900000, "rect", null, 100, para(s.title, titleSize(s.title, 3400), true, false, tx, "l", 0), "ctr", 0));
        sp.append(shape("Accent", 700000, 1380000, 900000, 56000, "rect", ac, 100, "", "t", 0));
        StringBuilder ps = new StringBuilder();
        if (!s.body.isEmpty()) ps.append(para(s.body, 2000, false, false, mu, "l", 0));
        int sz = bulletSize(s, im);
        for (String b : s.bullets) ps.append(bullet(b, sz, tx, ac));
        if (ps.length() > 0) sp.append(shape("Body", 700000, 1700000, bw, 4500000, "rect", null, 100, ps.toString(), "t", 0));
        if (im) sp.append(pic(imgRid, s.image, 6900000L, 1700000L, 4600000L, 4400000L, "roundRect"));
      }
    }
    if (showNum) sp.append(shape("Number", 10700000, 6330000, 800000, 320000, "rect", null, 100, para(String.valueOf(index), 1100, false, false, layout.equals("section") ? "FFFFFF" : mu, "r", 0), "ctr", 0));
    return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><p:sld xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\"><p:cSld><p:bg><p:bgPr><a:solidFill><a:srgbClr val=\"" + bgFill + "\"/></a:solidFill><a:effectLst/></p:bgPr></p:bg><p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>" + sp + "</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>";
  }

  public static void write(File out, byte[] template, String theme, List<Slide> slides) throws IOException {
    String[] c = THEMES.getOrDefault(theme == null ? "" : theme.toLowerCase(), THEMES.get("midnight"));
    Map<String, byte[]> files = new LinkedHashMap<>();
    try (ZipInputStream zi = new ZipInputStream(new ByteArrayInputStream(template))) {
      ZipEntry e; byte[] buf = new byte[65536];
      while ((e = zi.getNextEntry()) != null) { ByteArrayOutputStream bo = new ByteArrayOutputStream(); int k; while ((k = zi.read(buf)) > 0) bo.write(buf, 0, k); files.put(e.getName(), bo.toByteArray()); }
    }
    String ct = new String(files.get("[Content_Types].xml"), "UTF-8");
    String pres = new String(files.get("ppt/presentation.xml"), "UTF-8");
    String prel = new String(files.get("ppt/_rels/presentation.xml.rels"), "UTF-8");
    StringBuilder ctAdd = new StringBuilder(), relAdd = new StringBuilder(), idLst = new StringBuilder("<p:sldIdLst>");
    Set<String> exts = new HashSet<>();
    int mediaN = 0;
    for (int i = 1; i <= slides.size(); i++) {
      Slide s = slides.get(i - 1);
      String imgRid = null; StringBuilder srel = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout7.xml\"/>");
      if (s.image != null && s.image.data != null) {
        mediaN++; String ext = s.image.ext.equals("jpeg") ? "jpg" : s.image.ext; String name = "image" + mediaN + "." + ext;
        files.put("ppt/media/" + name, s.image.data); exts.add(ext); imgRid = "rId2";
        srel.append("<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"../media/" + name + "\"/>");
      }
      srel.append("</Relationships>");
      files.put("ppt/slides/slide" + i + ".xml", slideXml(s, i, slides.size(), c, imgRid).getBytes("UTF-8"));
      files.put("ppt/slides/_rels/slide" + i + ".xml.rels", srel.toString().getBytes("UTF-8"));
      ctAdd.append("<Override PartName=\"/ppt/slides/slide" + i + ".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>");
      relAdd.append("<Relationship Id=\"rId" + (100 + i) + "\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide" + i + ".xml\"/>");
      idLst.append("<p:sldId id=\"" + (255 + i) + "\" r:id=\"rId" + (100 + i) + "\"/>");
    }
    idLst.append("</p:sldIdLst>");
    for (String e : exts) { String mime = e.equals("png") ? "image/png" : e.equals("gif") ? "image/gif" : e.equals("webp") ? "image/webp" : "image/jpeg"; if (!ct.contains("Extension=\"" + e + "\"")) ctAdd.insert(0, "<Default Extension=\"" + e + "\" ContentType=\"" + mime + "\"/>"); }
    ct = ct.replace("</Types>", ctAdd + "</Types>");
    prel = prel.replace("</Relationships>", relAdd + "</Relationships>");
    pres = pres.replaceAll("<p:sldIdLst\\s*/>|<p:sldIdLst>.*?</p:sldIdLst>", "");
    pres = pres.replace("<p:sldSz", idLst + "<p:sldSz");
    files.put("[Content_Types].xml", ct.getBytes("UTF-8")); files.put("ppt/presentation.xml", pres.getBytes("UTF-8")); files.put("ppt/_rels/presentation.xml.rels", prel.getBytes("UTF-8"));
    if (out.getAbsoluteFile().getParentFile() != null) out.getAbsoluteFile().getParentFile().mkdirs();
    try (ZipOutputStream zo = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))) {
      for (Map.Entry<String, byte[]> e : files.entrySet()) { zo.putNextEntry(new ZipEntry(e.getKey())); zo.write(e.getValue()); zo.closeEntry(); }
    }
  }
}
