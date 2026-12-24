-- P0 建表脚本（P0 共 9 张表；单一事实源：开发库与测试库执行同一份）
-- 库：travel_share / travel_share_test，字符集 utf8mb4，排序规则 utf8mb4_unicode_ci
-- 注意：username 唯一性不区分大小写依赖 utf8mb4_unicode_ci 的自然行为，不额外写 LOWER() 查重。

CREATE TABLE IF NOT EXISTS `user` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`    VARCHAR(20)     NOT NULL COMMENT '用户名，唯一且不区分大小写',
    `password`    VARCHAR(100)    NOT NULL COMMENT 'BCrypt 密文',
    `nickname`    VARCHAR(20)     NOT NULL COMMENT '昵称（不唯一，默认等于用户名）',
    `avatar`      VARCHAR(255)    DEFAULT NULL COMMENT '头像相对 URL',
    `intro`       VARCHAR(200)    DEFAULT NULL COMMENT '个人简介',
    `role`        VARCHAR(10)     NOT NULL DEFAULT 'USER' COMMENT 'USER / ADMIN',
    `status`      TINYINT         NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 禁用',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标，与 status 语义分离',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户表';

-- ============================================================
-- P0 其余 8 张表（HLD §3.2：P0 共 9 张；report 表 P2 排除不建）
-- 逻辑删除适用域（方案 §7.3）：业务实体表带 deleted；like_record / collect_record /
-- article_tag 不设 deleted（取消即物理删除 / 随攻略保存整体重建）。
-- ============================================================

CREATE TABLE IF NOT EXISTS `destination` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(50)     NOT NULL COMMENT '目的地名称',
    `cover_img`   VARCHAR(255)    DEFAULT NULL COMMENT '封面图相对 URL',
    `intro`       VARCHAR(500)    DEFAULT NULL COMMENT '目的地简介',
    `sort`        INT             NOT NULL DEFAULT 0 COMMENT '排序，升序',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_sort` (`sort`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '目的地表';

CREATE TABLE IF NOT EXISTS `article` (
    `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`        BIGINT UNSIGNED NOT NULL COMMENT '作者用户 id',
    `destination_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '所属目的地 id（草稿可空）',
    `title`          VARCHAR(50)     NOT NULL COMMENT '标题',
    `content`        LONGTEXT        DEFAULT NULL COMMENT '富文本正文（jsoup 白名单过滤后入库）',
    `content_text`   LONGTEXT        DEFAULT NULL COMMENT '纯文本副本（关键词搜索用，GDD §6.2 增量列）',
    `cover_img`      VARCHAR(255)    DEFAULT NULL COMMENT '封面图相对 URL',
    `days`           INT             DEFAULT NULL COMMENT '行程天数（1–365）',
    `cost`           INT             DEFAULT NULL COMMENT '人均花费（整型元，0–999999）',
    `view_count`     INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '浏览量',
    `like_count`     INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '点赞数（冗余计数）',
    `collect_count`  INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '收藏数（冗余计数）',
    `comment_count`  INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '评论数（冗余计数，恒等可见评论数）',
    `status`         TINYINT         NOT NULL DEFAULT 0 COMMENT '0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架',
    `reject_reason`  VARCHAR(500)    DEFAULT NULL COMMENT '驳回 / 下架理由留痕',
    `deleted`        TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标，与 status 语义分离',
    `create_time`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_destination_id` (`destination_id`),
    KEY `idx_status_create_time` (`status`, `create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '攻略表';

-- 不建 UNIQUE(name)：逻辑删除后同名标签需可重建，唯一性由业务层在 deleted = 0 范围内校验。
CREATE TABLE IF NOT EXISTS `tag` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(30)     NOT NULL COMMENT '标签名',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '标签表';

-- 关联行随攻略保存整体重建，无 deleted 语义；标签逻辑删后历史关联行留库不清理。
CREATE TABLE IF NOT EXISTS `article_tag` (
    `article_id` BIGINT UNSIGNED NOT NULL COMMENT '攻略 id',
    `tag_id`     BIGINT UNSIGNED NOT NULL COMMENT '标签 id',
    PRIMARY KEY (`article_id`, `tag_id`),
    KEY `idx_tag_id` (`tag_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '攻略-标签关联表';

CREATE TABLE IF NOT EXISTS `comment` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `article_id`  BIGINT UNSIGNED NOT NULL COMMENT '所属攻略 id',
    `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '评论人用户 id',
    `content`     VARCHAR(500)    NOT NULL COMMENT '评论内容',
    `parent_id`   BIGINT UNSIGNED DEFAULT NULL COMMENT '父评论 id（P1 二级评论预留，P0 恒空）',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_article_create` (`article_id`, `create_time`),
    KEY `idx_user_id` (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '评论表';

-- 取消点赞即物理删除关联行，故不设 deleted 旗标；user_id + article_id 唯一索引持续防重（取消后可再赞）。
CREATE TABLE IF NOT EXISTS `like_record` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '点赞用户 id',
    `article_id`  BIGINT UNSIGNED NOT NULL COMMENT '被点赞攻略 id',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_article` (`user_id`, `article_id`),
    KEY `idx_user_create` (`user_id`, `create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '点赞记录表';

-- 取消收藏即物理删除关联行，结构与索引同 like_record。
CREATE TABLE IF NOT EXISTS `collect_record` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '收藏用户 id',
    `article_id`  BIGINT UNSIGNED NOT NULL COMMENT '被收藏攻略 id',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_article` (`user_id`, `article_id`),
    KEY `idx_user_create` (`user_id`, `create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '收藏记录表';

CREATE TABLE IF NOT EXISTS `carousel` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `img_url`     VARCHAR(255)    NOT NULL COMMENT '轮播图片相对 URL',
    `target_type` VARCHAR(20)     NOT NULL COMMENT '跳转目标类型：ARTICLE / DESTINATION',
    `target_id`   BIGINT UNSIGNED NOT NULL COMMENT '跳转目标 id（类型化对象选择器，不存自由文本外链）',
    `sort`        INT             NOT NULL DEFAULT 0 COMMENT '排序，升序',
    `status`      TINYINT         NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_status_sort` (`status`, `sort`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '轮播图表';
