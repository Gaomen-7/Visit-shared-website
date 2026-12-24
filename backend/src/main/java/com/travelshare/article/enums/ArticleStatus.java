package com.travelshare.article.enums;

/**
 * 攻略审核状态机五态（SRS §1.3）：0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架。
 *
 * <p>八条边之外的迁移一律不存在；一切状态迁移必须走带期望状态条件的乐观锁更新。
 */
public enum ArticleStatus {

    DRAFT(0),
    PENDING(1),
    APPROVED(2),
    REJECTED(3),
    OFF_SHELF(4);

    private final int code;

    ArticleStatus(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}