package com.lemon.erp.modules.ecom.aplus.service;

import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A+ 页面内容（contentDocument）的检查与取值。只检查结构，其余内容（不认识的模块、字段）不改动
 */
final class AplusDocuments {

    /** 卖家每个页面最多的模块数 */
    static final int MAX_MODULES = 7;
    static final int MAX_LENGTH = 1_000_000;
    static final String DEFAULT_TYPE = "EBC";

    private AplusDocuments() {
    }

    /** 写入名称、语言和默认内容类型，返回要保存的 JSON */
    static ObjectNode prepare(JsonNode document, String name, String locale) {
        if (!document.isObject() || !document.path("contentModuleList").isArray()) {
            throw new BizException("ecom.error.aplus.documentInvalid");
        }
        for (JsonNode m : document.path("contentModuleList")) {
            if (HttpJson.text(m, "contentModuleType") == null) {
                throw new BizException("ecom.error.aplus.documentInvalid");
            }
        }
        ObjectNode doc = ((ObjectNode) document).deepCopy();
        doc.put("name", name);
        doc.put("locale", locale);
        if (HttpJson.text(doc, "contentType") == null) {
            doc.put("contentType", DEFAULT_TYPE);
        }
        if (doc.toString().length() > MAX_LENGTH) {
            throw new BizException("ecom.error.aplus.tooLarge");
        }
        return doc;
    }

    /** 保存到亚马逊前的检查：模块数、图片都已上传并填写替代文字 */
    static void checkComplete(JsonNode doc) {
        int modules = doc.path("contentModuleList").size();
        if (modules == 0) {
            throw new BizException("ecom.error.aplus.noModule");
        }
        if (modules > MAX_MODULES) {
            throw new BizException("ecom.error.aplus.tooManyModules", MAX_MODULES);
        }
        int i = 0;
        for (JsonNode m : doc.path("contentModuleList")) {
            i++;
            checkImages(m, i);
        }
    }

    private static void checkImages(JsonNode node, int module) {
        if (node.has("imageCropSpecification") && node.has("uploadDestinationId")
                && (isBlank(node, "uploadDestinationId") || isBlank(node, "altText"))) {
            throw new BizException("ecom.error.aplus.imageIncomplete", module);
        }
        node.forEach(c -> checkImages(c, module));
    }

    private static boolean isBlank(JsonNode node, String field) {
        String v = HttpJson.text(node, field);
        return v == null || v.isBlank();
    }

    /** 内容中的全部图片上传标识 */
    static Set<String> imageIds(JsonNode node) {
        Set<String> out = new LinkedHashSet<>();
        collect(node, out);
        return out;
    }

    private static void collect(JsonNode node, Set<String> out) {
        if (node.isObject()) {
            String id = HttpJson.text(node, "uploadDestinationId");
            if (id != null && !id.isBlank()) {
                out.add(id);
            }
        }
        node.forEach(c -> collect(c, out));
    }
}
