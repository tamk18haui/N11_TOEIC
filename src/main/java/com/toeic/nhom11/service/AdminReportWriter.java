package com.toeic.nhom11.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import java.awt.Color;
import java.io.*;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

/** Tạo tài liệu thực trên máy chủ, không dùng window.print. */
public final class AdminReportWriter {
    private AdminReportWriter() {}
    private static final Color BLUE=new Color(28,82,121), PALE=new Color(237,244,249), INK=new Color(29,40,53);
    private static final String[] SKILLS={"Kỹ năng","Lượt nộp","Số câu đúng","Tổng số câu","Tỷ lệ đúng (%)","Điểm thi TB"};
    private static final String[] STUDENTS={"ID","Học viên","Email","Lượt nộp","Tỷ lệ đúng (%)","Điểm thi TB"};
    private static final String[] SUMMARY={"Chỉ số","Giá trị"};
    private static final String[] DAILY={"Ngày","Lượt nộp"};
    private static final String NOTE="Điểm thi trung bình chỉ tính bài có điểm quy đổi đã lưu. Ô trống: chưa có dữ liệu. Chỉ số tài khoản/học liệu là hiện trạng khi xuất; biểu đồ luôn là 7 ngày gần nhất.";
    private static String str(Object v){return v==null?"—":Normalizer.normalize(String.valueOf(v),Normalizer.Form.NFC).replaceAll("[\\p{Cntrl}&&[^\\n\\t]]","");}
    private static BaseFont font(String env,boolean bold) throws Exception {
        var paths=new ArrayList<String>(); String custom=System.getenv(env); if(custom!=null&&!custom.isBlank())paths.add(custom);
        String win=System.getenv("WINDIR"); if(win!=null)paths.add(Path.of(win,"Fonts",bold?"arialbd.ttf":"arial.ttf").toString());
        paths.add("/usr/share/fonts/truetype/dejavu/DejaVuSans"+(bold?"-Bold":"")+".ttf");
        paths.add("/usr/share/fonts/truetype/liberation2/LiberationSans-"+(bold?"Bold":"Regular")+".ttf");
        paths.add("/System/Library/Fonts/Supplemental/Arial"+(bold?" Bold":"")+".ttf");
        for(String p:paths)if(Files.isRegularFile(Path.of(p)))return BaseFont.createFont(p,BaseFont.IDENTITY_H,BaseFont.EMBEDDED);
        if(bold)return font("N11_PDF_FONT",false);
        throw new IOException("Không tìm thấy font Unicode. Đặt N11_PDF_FONT trỏ đến font TTF hỗ trợ tiếng Việt.");
    }
    private static void paragraph(Document d,String text,Font font,float after) throws DocumentException {var p=new Paragraph(text,font);p.setSpacingAfter(after);d.add(p);}
    private static PdfPCell cell(String text,Font f,Color bg){var c=new PdfPCell(new Phrase(text,f));c.setPadding(7);c.setBorderColor(new Color(215,225,233));if(bg!=null)c.setBackgroundColor(bg);return c;}
    private static void table(Document d,String[] cols,List<List<Object>> rows,float[] widths,Font normal,Font head) throws DocumentException {
        var t=new PdfPTable(widths);t.setWidthPercentage(100);t.setHeaderRows(1);t.setSplitLate(false);t.setSpacingAfter(14);
        for(String h:cols)t.addCell(cell(h,head,BLUE));
        if(rows.isEmpty()){var c=cell("Chưa có dữ liệu",normal,null);c.setColspan(cols.length);t.addCell(c);}
        int i=0;for(var r:rows){Color bg=i++%2==0?Color.WHITE:PALE;for(Object v:r)t.addCell(cell(str(v),normal,bg));}
        d.add(t);
    }
    public static byte[] pdf(AdminReportService.Report r) throws Exception {
        BaseFont regular=font("N11_PDF_FONT",false), bold=font("N11_PDF_FONT_BOLD",true);
        var normal=new Font(regular,10,Font.NORMAL,INK);var title=new Font(bold,21,Font.NORMAL,BLUE);var section=new Font(bold,13,Font.NORMAL,BLUE);var header=new Font(bold,10,Font.NORMAL,Color.WHITE);
        var out=new ByteArrayOutputStream();var d=new Document(PageSize.A4.rotate(),36,36,36,42);var writer=PdfWriter.getInstance(d,out);
        writer.setPageEvent(new PdfPageEventHelper(){@Override public void onEndPage(PdfWriter w,Document doc){var cb=w.getDirectContent();cb.setColorFill(INK);cb.beginText();cb.setFontAndSize(regular,9);cb.setTextMatrix(36,22);cb.showText("N11 TOEIC  |  Báo cáo quản trị");cb.setTextMatrix(doc.getPageSize().getWidth()-83,22);cb.showText("Trang "+w.getPageNumber());cb.endText();}});
        d.addTitle(r.title());d.addAuthor("N11 TOEIC");d.open();
        try {
            paragraph(d,"N11 TOEIC  /  QUẢN TRỊ HỌC TẬP",section,6);paragraph(d,r.title(),title,8);paragraph(d,"Thời gian: "+r.period()+"  |  Xuất lúc: "+r.generated(),normal,4);paragraph(d,r.scope(),normal,12);
            paragraph(d,"1. Tổng quan",section,6);table(d,SUMMARY,r.summary(),new float[]{3,1},normal,header);
            if(r.summary().size()>8)d.newPage();
            paragraph(d,"2. Kết quả theo kỹ năng",section,6);table(d,SKILLS,r.skills(),new float[]{1.5f,1,1,1,1.2f,1.2f},normal,header);
            if(r.summary().size()<=8)d.newPage();
            paragraph(d,"3. Lượt nộp trong 7 ngày gần nhất",section,6);
            long max=r.daily().stream().mapToLong(x->((Number)x.get(1)).longValue()).max().orElse(0);var chart=new PdfPTable(new float[]{1.1f,5,1});chart.setWidthPercentage(100);chart.setSpacingAfter(14);
            for(var line:r.daily()){chart.addCell(cell(str(line.get(0)),normal,PALE));var bar=cell("",normal,Color.WHITE);bar.setFixedHeight(25);final double fraction=max==0?0:((Number)line.get(1)).doubleValue()/max;bar.setCellEvent((c,rect,canvases)->{if(fraction>0){var canvas=canvases[PdfPTable.BACKGROUNDCANVAS];canvas.setColorFill(BLUE);canvas.rectangle(rect.getLeft()+5,rect.getBottom()+5,(float)((rect.getWidth()-10)*fraction),rect.getHeight()-10);canvas.fill();}});chart.addCell(bar);chart.addCell(cell(str(line.get(1)),normal,PALE));}d.add(chart);
            if(r.summary().size()>8)d.newPage();
            paragraph(d,"4. Kết quả từng học viên ("+r.students().size()+")",section,6);table(d,STUDENTS,r.students(),new float[]{.6f,2.1f,3.0f,1,1.3f,1.1f},normal,header);paragraph(d,NOTE,normal,0);
        } finally {d.close();}return out.toByteArray();
    }
    private static String xml(String s){return s.codePoints().filter(c->c==9||c==10||c==13||(c>=32&&c<=0xd7ff)||(c>=0xe000&&c<=0xfffd)||(c>=0x10000&&c<=0x10ffff)).collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString().replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;");}
    private static void entry(ZipOutputStream z,String name,String content)throws IOException{z.putNextEntry(new ZipEntry(name));z.write(content.getBytes(StandardCharsets.UTF_8));z.closeEntry();}
    private static String sheet(String[] headers,List<List<Object>> rows,int[] widths){StringBuilder s=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><cols>");for(int i=0;i<widths.length;i++)s.append("<col min=\"").append(i+1).append("\" max=\"").append(i+1).append("\" width=\"").append(widths[i]).append("\" customWidth=\"1\"/>");s.append("</cols><sheetData>");if(rows.size()>1048575)throw new IllegalArgumentException("Báo cáo vượt giới hạn dòng Excel");var all=new ArrayList<List<Object>>();all.add(new ArrayList<>(List.of(headers)));all.addAll(rows);int n=0;for(var row:all){n++;s.append("<row r=\"").append(n).append("\">");int i=0;for(Object v:row){String ref=String.valueOf((char)('A'+i++))+n;String style=n==1?"1":"0";if(v instanceof Number)s.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\"><v>").append(v).append("</v></c>");else if(v!=null)s.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(xml(String.valueOf(v))).append("</t></is></c>");}s.append("</row>");}return s.append("</sheetData><autoFilter ref=\"A1:").append((char)('A'+headers.length-1)).append(n).append("\"/></worksheet>").toString();}
    public static byte[] xlsx(AdminReportService.Report r)throws IOException{
        var bytes=new ByteArrayOutputStream();var summary=new ArrayList<List<Object>>();summary.add(List.of("Báo cáo",r.title()));summary.add(List.of("Thời gian",r.period()));summary.add(List.of("Xuất lúc",r.generated()));summary.add(List.of("Phạm vi",r.scope()));summary.addAll(r.summary());summary.add(List.of("Ghi chú",NOTE));
        String[] names={"Tổng quan","Kỹ năng","7 ngày gần nhất","Học viên"};String[] sheets={sheet(SUMMARY,summary,new int[]{40,100}),sheet(SKILLS,r.skills(),new int[]{24,15,18,18,20,18}),sheet(DAILY,r.daily(),new int[]{22,18}),sheet(STUDENTS,r.students(),new int[]{12,35,45,16,20,18})};
        try(var z=new ZipOutputStream(bytes,StandardCharsets.UTF_8)){
            String ct="<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>";
            String rel="http://schemas.openxmlformats.org/officeDocument/2006/relationships/";String start="<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">";
            entry(z,"_rels/.rels",start+"<Relationship Id=\"rId1\" Type=\""+rel+"officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
            String wb="<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\""+rel.substring(0,rel.length()-1)+"\"><sheets>";String wr=start;
            for(int i=1;i<=names.length;i++){ct+="<Override PartName=\"/xl/worksheets/sheet"+i+".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>";wb+="<sheet name=\""+xml(names[i-1])+"\" sheetId=\""+i+"\" r:id=\"rId"+i+"\"/>";wr+="<Relationship Id=\"rId"+i+"\" Type=\""+rel+"worksheet\" Target=\"worksheets/sheet"+i+".xml\"/>";entry(z,"xl/worksheets/sheet"+i+".xml",sheets[i-1]);}
            entry(z,"[Content_Types].xml",ct+"</Types>");entry(z,"xl/workbook.xml",wb+"</sheets></workbook>");entry(z,"xl/_rels/workbook.xml.rels",wr+"<Relationship Id=\"rId5\" Type=\""+rel+"styles\" Target=\"styles.xml\"/></Relationships>");
            entry(z,"xl/styles.xml","""
                <?xml version="1.0" encoding="UTF-8"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF1C5279"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>
                """.strip());
        }return bytes.toByteArray();
    }
}
