package com.lemon.erp.modules.ecom.aplus.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.lemon.erp.common.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 上传到亚马逊的 A+ 图片：亚马逊只返回上传标识，本地保留一份用于预览
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_aplus_image")
public class EcomAplusImage extends BaseEntity {

    private Long storeId;
    private String uploadId;
    private String url;
    private String name;
    private Integer width;
    private Integer height;
}
