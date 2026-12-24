package com.lemon.erp.modules.ecom.aplus.dto;

/**
 * A+ 页面的返回数据
 */
public final class AplusViews {

    private AplusViews() {
    }

    /** 图片：上传标识 → 本地地址与尺寸 */
    public record Image(String uploadId, String url, String name, Integer width, Integer height) {
    }

    /**
     * 亚马逊返回的校验问题
     *
     * @param error true 为错误（不能发布），false 为提醒
     */
    public record Issue(boolean error, String code, String message) {
    }

    /** 同步结果 */
    public record SyncOutcome(int total, int created, int updated, int removed) {
    }
}
