package com.lemon.erp.modules.ecom.vat.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.framework.file.FileStorageService;
import com.lemon.erp.framework.print.PdfPrinter;
import com.lemon.erp.framework.print.PdfPrinter.Column;
import com.lemon.erp.framework.print.PdfPrinter.Field;
import com.lemon.erp.modules.ecom.vat.dto.VatViews;
import com.lemon.erp.modules.ecom.vat.entity.EcomVatInvoice;
import com.lemon.erp.modules.ecom.vat.mapper.EcomVatInvoiceMapper;
import com.lemon.erp.modules.ecom.vat.model.VatInvoiceType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * VAT 发票 PDF：按发票快照生成一次后存到附件目录，下载、上传都用同一份。内容固定为英文
 */
@Component
@RequiredArgsConstructor
public class VatInvoicePdf {

    /** 打印模板标识，平台可上传这个标识的 JRXML 替换默认版式 */
    static final String PRINT_TYPE = "ecom.vatInvoice";
    private static final String DIR = "vat-invoice";

    private final PdfPrinter printer;
    private final FileStorageService fileStorageService;
    private final EcomVatInvoiceMapper invoiceMapper;

    /** 读取存档的 PDF，没有时生成并存档 */
    public byte[] read(EcomVatInvoice i) {
        if (i.getPdfFile() != null) {
            Path file = fileStorageService.resolveAttachment(i.getPdfFile());
            try {
                if (Files.isRegularFile(file)) {
                    return Files.readAllBytes(file);
                }
            } catch (IOException e) {
                throw new BizException("ecom.error.vat.pdfFailed", e.getMessage());
            }
        }
        byte[] pdf = printer.pdf(PRINT_TYPE, document(i), Locale.ENGLISH);
        String relative = DIR + "/" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM")) + "/" + UUID.randomUUID().toString().replace("-", "") + ".pdf";
        Path target = fileStorageService.resolveAttachment(relative);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, pdf);
        } catch (IOException e) {
            throw new BizException("ecom.error.vat.pdfFailed", e.getMessage());
        }
        invoiceMapper.update(Wrappers.<EcomVatInvoice>lambdaUpdate().set(EcomVatInvoice::getPdfFile, relative).eq(EcomVatInvoice::getId, i.getId()));
        i.setPdfFile(relative);
        return pdf;
    }

    static PdfPrinter.PdfDoc document(EcomVatInvoice i) {
        boolean credit = i.getInvoiceType() == VatInvoiceType.CREDIT_NOTE;
        List<Field> fields = new ArrayList<>();
        fields.add(new Field(credit ? "Credit Note No." : "Invoice No.", i.getInvoiceNo(), false));
        fields.add(new Field(credit ? "Credit Note Date" : "Invoice Date", i.getInvoiceDate().toString(), false));
        fields.add(new Field("Order No.", i.getPlatformOrderNo(), false));
        fields.add(new Field("Currency", i.getCurrency(), false));
        if (credit) {
            fields.add(new Field("Original Invoice", i.getOriginNo(), false));
            if (i.getReason() != null) {
                fields.add(new Field("Reason", i.getReason(), true));
            }
        }
        fields.add(new Field("Seller", i.getSellerName(), true));
        fields.add(new Field("Seller VAT No.", i.getSellerVatNo(), true));
        fields.add(new Field("Seller Address", i.getSellerAddress(), true));
        fields.add(new Field("Bill To", i.getBuyerName(), true));
        fields.add(new Field("Address", i.getBuyerAddress(), true));
        if (i.getBuyerVatNo() != null) {
            fields.add(new Field("Buyer VAT No.", i.getBuyerVatNo(), true));
        }
        List<Column> columns = List.of(new Column("description", "Description", false, null), new Column("sku", "SKU", false, 28),
                new Column("qty", "Qty", true, 12), new Column("net", "Net", true, 22), new Column("rate", "VAT %", true, 16),
                new Column("vat", "VAT", true, 20), new Column("gross", "Total", true, 24));
        List<Map<String, String>> rows = new ArrayList<>();
        String rate = Decimal.plain(i.getVatRate());
        for (VatViews.Line l : i.getLines()) {
            Map<String, String> r = new LinkedHashMap<>();
            r.put("description", l.description());
            r.put("sku", l.sku());
            r.put("qty", Decimal.plain(l.qty()));
            r.put("net", Decimal.money(l.net()));
            r.put("rate", rate);
            r.put("vat", Decimal.money(l.vat()));
            r.put("gross", Decimal.money(l.gross()));
            rows.add(r);
        }
        Map<String, String> totals = new LinkedHashMap<>();
        totals.put("net", Decimal.money(i.getNetAmount()));
        totals.put("vat", Decimal.money(i.getVatAmount()));
        totals.put("gross", Decimal.money(i.getGrossAmount()));
        return new PdfPrinter.PdfDoc(credit ? "Credit Note" : "VAT Invoice", i.getInvoiceNo(), i.getSellerName(), i.getNote(), fields, columns, rows, totals);
    }

    /** 数字格式：金额两位小数，数量、税率去掉末尾的 0 */
    private static final class Decimal {
        static String money(BigDecimal v) {
            return v == null ? "" : String.format(Locale.ROOT, "%,.2f", v);
        }

        static String plain(BigDecimal v) {
            return v == null ? "" : v.stripTrailingZeros().toPlainString();
        }
    }
}
