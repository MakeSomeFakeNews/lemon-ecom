package com.lemon.erp.modules.ecom.aplus.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lemon.erp.common.base.BaseEntity;
import com.lemon.erp.modules.ecom.aplus.dto.AplusViews;
import com.lemon.erp.modules.ecom.aplus.model.AplusStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A+ 页面：内容按亚马逊的 contentDocument 原样保存（JSON），系统不认识的模块和字段原样保留
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ecom_aplus_content")
public class EcomAplusContent extends BaseEntity {

    private Long storeId;
    /** 亚马逊的内容标识，还没有保存到亚马逊时为空 */
    private String contentKey;
    private String name;
    private String locale;
    /** 内容类型 EBC / EMC / BrandStory */
    private String contentType;
    private AplusStatus status;
    /** 本地有修改还没有保存到亚马逊 1是 */
    private Integer dirty;
    @JsonIgnore
    private String documentJson;
    /** 关联的 ASIN（逗号分隔） */
    @JsonIgnore
    private String asins;
    private Integer asinCount;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime amzUpdateTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime submitTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime syncTime;
    /** 最近一次校验、保存、提交失败的原因 */
    private String errorMsg;
    private String remark;
    private Long createBy;

    @TableField(exist = false)
    private String storeName;
    @TableField(exist = false)
    private JsonNode document;
    @TableField(exist = false)
    private List<String> asinList;
    /** 内容中图片的本地地址 */
    @TableField(exist = false)
    private List<AplusViews.Image> images;
}
