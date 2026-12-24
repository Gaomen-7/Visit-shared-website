package com.travelshare.article.dto;

import java.util.List;

import lombok.Data;

/**
 * 攻略写侧统一入参（FR-ART-01 / FR-ART-05）。
 *
 * <p>action 仅允许 "DRAFT"（存草稿）或 "SUBMIT"（提交审核）；两档字段校验差异由 Service 按档位执行，
 * 不使用 Bean Validation 注解，避免原始串长度与 trim 后长度语义错位。
 */
@Data
public class ArticleSaveRequest {

    /** "DRAFT" 存草稿 / "SUBMIT" 提交审核。 */
    private String action;

    private String title;

    private Long destinationId;

    private List<Long> tagIds;

    private String coverImg;

    private String content;

    /** 行程天数，可选 1–365。 */
    private Integer days;

    /** 人均花费（整型元），可选 0–999999。 */
    private Integer cost;
}