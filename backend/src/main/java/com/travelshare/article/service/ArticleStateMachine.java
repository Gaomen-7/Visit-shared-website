package com.travelshare.article.service;

import java.util.List;

import com.travelshare.common.BizException;

/**
 * 审核状态机的唯一事实源（SRS §1.3）：八条边集中在这里定义，一切迁移经本表查期望态。
 *
 * <p>任何接口都不得自行散落「当前是 X 态就……」的判断——额外的边只能加在这张表里。
 * 表只描述「从哪到哪」；真正的并发守卫是 Mapper 的条件更新（affected = 0 → 乐观锁拒绝）。
 */
public final class ArticleStateMachine {

    /** 攻略五态：0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架。 */
    public static final int DRAFT = 0;
    public static final int PENDING = 1;
    public static final int APPROVED = ArticleVisibility.APPROVED;
    public static final int REJECTED = 3;
    public static final int OFF = 4;

    public static final String ACTION_SAVE_DRAFT = "saveDraft";
    public static final String ACTION_SUBMIT = "submit";
    public static final String ACTION_APPROVE = "approve";
    public static final String ACTION_REJECT = "reject";
    public static final String ACTION_OFF = "off";
    public static final String ACTION_RESTORE = "restore";

    /** 一条允许的迁移边：动作 + 起点态 + 终点态。 */
    public static final class Edge {
        private final String action;
        private final int fromStatus;
        private final int toStatus;

        Edge(String action, int fromStatus, int toStatus) {
            this.action = action;
            this.fromStatus = fromStatus;
            this.toStatus = toStatus;
        }

        public String getAction() {
            return action;
        }

        public int getFromStatus() {
            return fromStatus;
        }

        public int getToStatus() {
            return toStatus;
        }
    }

    /**
     * SRS §1.3 的八条边，逐条硬编码、不增不减：
     * ① submit / ② approve / ③ reject / ④ rejected→draft / ⑤ approved→draft /
     * ⑥ off / ⑦ restore / ⑧ off→draft。
     */
    private static final List<Edge> EDGES = List.of(
            new Edge(ACTION_SUBMIT, DRAFT, PENDING),
            new Edge(ACTION_APPROVE, PENDING, APPROVED),
            new Edge(ACTION_REJECT, PENDING, REJECTED),
            new Edge(ACTION_SAVE_DRAFT, REJECTED, DRAFT),
            new Edge(ACTION_SAVE_DRAFT, APPROVED, DRAFT),
            new Edge(ACTION_OFF, APPROVED, OFF),
            new Edge(ACTION_RESTORE, OFF, APPROVED),
            new Edge(ACTION_SAVE_DRAFT, OFF, DRAFT));

    /** 草稿自身再编辑不发生迁移；仍需走同一条条件更新以保证并发安全。 */
    private static final Edge IDENTITY_DRAFT = new Edge(ACTION_SAVE_DRAFT, DRAFT, DRAFT);

    private ArticleStateMachine() {
    }

    /** 作者「存草稿」：按当前态命中边④ / ⑤ / ⑧；草稿自身是身份操作。 */
    public static Edge requireSaveDraft(int currentStatus) {
        if (currentStatus == DRAFT) {
            return IDENTITY_DRAFT;
        }
        Edge edge = find(ACTION_SAVE_DRAFT, currentStatus);
        if (edge == null) {
            throw illegal();
        }
        return edge;
    }

    /** 「提交审核」的出生边：只允许 draft → pending；其余状态必须先落草稿（组合提交）。 */
    public static Edge requireSubmit(int currentStatus) {
        Edge edge = find(ACTION_SUBMIT, currentStatus);
        if (edge == null) {
            throw new BizException(400, "当前状态需先存草稿后才能提交审核");
        }
        return edge;
    }

    /** 管理员的四个审核动作：approve / reject / off / restore，按当前态查唯一期望边。 */
    public static Edge requireAudit(String action, int currentStatus) {
        if (!isAuditAction(action)) {
            throw new BizException(400, "不支持的审核动作");
        }
        Edge edge = find(action, currentStatus);
        if (edge == null) {
            // 已知动作但当前态不符 = 状态冲突（由条件更新的期望值兜底），给乐观锁提示。
            throw new BizException(400, "内容状态已变更，请刷新后重试");
        }
        return edge;
    }

    /** 离开「需理由表态」的状态（进待审 / 通过）时清空理由留痕；其余迁移不动理由。 */
    public static boolean shouldClearReason(int toStatus) {
        return toStatus == PENDING || toStatus == APPROVED;
    }

    private static boolean isAuditAction(String action) {
        return ACTION_APPROVE.equals(action) || ACTION_REJECT.equals(action)
                || ACTION_OFF.equals(action) || ACTION_RESTORE.equals(action);
    }

    private static Edge find(String action, int fromStatus) {
        for (Edge edge : EDGES) {
            if (edge.getFromStatus() == fromStatus && edge.getAction().equals(action)) {
                return edge;
            }
        }
        return null;
    }

    private static BizException illegal() {
        return new BizException(400, "当前状态不允许该操作");
    }
}
