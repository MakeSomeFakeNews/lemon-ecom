package com.lemon.erp.framework.print;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 在服务端生成单据 PDF 的契约：由打印功能（system 模块）实现，业务模块需要把 PDF 存档或上传到第三方时使用。
 * 页面上的打印仍由前端组装单据后调用打印接口
 */
public interface PdfPrinter {

    /**
     * 按默认版式（A4 纵向）生成 PDF；平台上传了该模板标识的 JRXML 时按 JRXML
     *
     * @param type   模板标识，如 ecom.vatInvoice
     * @param locale 版式中固定文字（合计、备注）的语言
     */
    byte[] pdf(String type, PdfDoc doc, Locale locale);

    /**
     * 一张单据，值都是格式化后的文本；字段、列的名称只能是文字、数字和常用标点
     *
     * @param rows   明细行：列的 key → 文本
     * @param totals 合计行：列的 key → 文本，为空时不显示
     */
    record PdfDoc(String title, String no, String companyName, String note, List<Field> fields, List<Column> columns, List<Map<String, String>> rows,
                  Map<String, String> totals) {
    }

    /** 表头字段；wide 占整行 */
    record Field(String label, String value, boolean wide) {
    }

    /** 明细列；right 右对齐，width 为列宽（mm），为空时按剩余宽度分配 */
    record Column(String key, String title, boolean right, Integer width) {
    }
}
