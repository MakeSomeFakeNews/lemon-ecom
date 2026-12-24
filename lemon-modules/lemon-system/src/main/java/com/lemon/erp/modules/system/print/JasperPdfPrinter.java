package com.lemon.erp.modules.system.print;

import com.lemon.erp.framework.print.PdfPrinter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 服务端生成单据 PDF：组装为 {@link PrintDoc} 后由 {@link PrintService} 按默认版式生成。
 * PDF 使用的中文字体（STSong-Light）没有多数带变音符号的欧洲字母（ä、ß、ñ、ł 等，少数有的也是全角宽度），替换为通行的拉丁转写，避免打印成空白
 */
@Component
@RequiredArgsConstructor
public class JasperPdfPrinter implements PdfPrinter {

    private static final Map<Character, String> LETTERS = Map.ofEntries(Map.entry('ä', "ae"), Map.entry('ö', "oe"), Map.entry('ü', "ue"),
            Map.entry('Ä', "Ae"), Map.entry('Ö', "Oe"), Map.entry('Ü', "Ue"), Map.entry('ß', "ss"), Map.entry('ł', "l"), Map.entry('Ł', "L"), Map.entry('ø', "o"), Map.entry('Ø', "O"),
            Map.entry('æ', "ae"), Map.entry('Æ', "Ae"), Map.entry('œ', "oe"), Map.entry('Œ', "Oe"), Map.entry('đ', "d"), Map.entry('Đ', "D"),
            Map.entry('ð', "d"), Map.entry('þ', "th"), Map.entry('ı', "i"));

    private final PrintService printService;

    @Override
    public byte[] pdf(String type, PdfDoc doc, Locale locale) {
        LocaleContext saved = LocaleContextHolder.getLocaleContext();
        LocaleContextHolder.setLocale(locale);
        try {
            PrintRequest request = new PrintRequest();
            request.setType(type);
            request.setTitle(doc.title() + " " + doc.no());
            request.setDocs(List.of(convert(doc)));
            return printService.pdf(request);
        } finally {
            LocaleContextHolder.setLocaleContext(saved);
        }
    }

    private static PrintDoc convert(PdfDoc doc) {
        PrintDoc d = new PrintDoc();
        d.setTitle(doc.title());
        d.setNo(doc.no());
        d.setCompanyName(printable(doc.companyName()));
        d.setNote(printable(doc.note()));
        List<PrintDoc.Item> fields = new ArrayList<>();
        for (Field f : doc.fields()) {
            PrintDoc.Item i = new PrintDoc.Item();
            i.setKey(f.label());
            i.setLabel(f.label());
            i.setValue(printable(f.value()));
            i.setWide(f.wide());
            fields.add(i);
        }
        d.setFields(fields);
        List<PrintDoc.Column> columns = new ArrayList<>();
        for (Column c : doc.columns()) {
            PrintDoc.Column pc = new PrintDoc.Column();
            pc.setKey(c.key());
            pc.setTitle(c.title());
            pc.setRight(c.right());
            pc.setWidth(c.width());
            columns.add(pc);
        }
        d.setColumns(columns);
        d.setRows(new ArrayList<>(doc.rows().stream().map(JasperPdfPrinter::printable).toList()));
        d.setTotals(doc.totals() == null ? new LinkedHashMap<>() : printable(doc.totals()));
        return d;
    }

    private static Map<String, String> printable(Map<String, String> row) {
        Map<String, String> out = new LinkedHashMap<>();
        row.forEach((k, v) -> out.put(k, printable(v)));
        return out;
    }

    /** 字体中没有的字母去掉变音符号或转写 */
    static String printable(String s) {
        if (s == null || s.chars().allMatch(c -> c < 0x80)) {
            return s;
        }
        CharsetEncoder gbk = Charset.forName("GBK").newEncoder();
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (LETTERS.containsKey(c)) {
                sb.append(LETTERS.get(c));
            } else if (gbk.canEncode(c) && !(c >= 0xC0 && c < 0x250)) {
                sb.append(c);
            } else {
                String base = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
                sb.append(base.isEmpty() || !gbk.canEncode(base) ? "?" : base);
            }
        }
        return sb.toString();
    }
}
