-- P0 建表脚本（单一事实源：开发库与测试库执行同一份；按模块增量追加）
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

-- ---------------------------------------------------------------------------
-- 攻略读路径模块（article-read）：article / tag / article_tag / destination
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `destination` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(50)     NOT NULL COMMENT '目的地名称',
    `cover_img`   VARCHAR(255)    DEFAULT NULL COMMENT '封面相对 URL',
    `intro`       VARCHAR(500)    DEFAULT NULL COMMENT '简介',
    `sort`        INT             NOT NULL DEFAULT 0 COMMENT '选项列表排序值，升序',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_destination_sort` (`sort`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '目的地表';

CREATE TABLE IF NOT EXISTS `tag` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        VARCHAR(30)     NOT NULL COMMENT '标签名称',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_tag_name` (`name`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '标签表';

CREATE TABLE IF NOT EXISTS `article` (
    `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`       BIGINT UNSIGNED NOT NULL COMMENT '作者',
    `destination_id` BIGINT UNSIGNED DEFAULT NULL COMMENT '目的地（草稿可空）',
    `title`         VARCHAR(50)     NOT NULL COMMENT '标题',
    `content`       LONGTEXT        NOT NULL COMMENT '富文本正文（写入时经 jsoup 白名单过滤）',
    `content_text`  LONGTEXT        NOT NULL COMMENT '纯文本副本（与 content 同趟抽出，搜索只用它）',
    `cover_img`     VARCHAR(255)    DEFAULT NULL COMMENT '封面相对 URL，缺失为 NULL',
    `days`          INT             DEFAULT NULL COMMENT '行程天数',
    `cost`          INT             DEFAULT NULL COMMENT '人均花费（元）',
    `view_count`    INT             NOT NULL DEFAULT 0 COMMENT '浏览量',
    `like_count`    INT             NOT NULL DEFAULT 0 COMMENT '点赞数（冗余计数）',
    `collect_count` INT             NOT NULL DEFAULT 0 COMMENT '收藏数（冗余计数）',
    `comment_count` INT             NOT NULL DEFAULT 0 COMMENT '评论数（冗余计数）',
    `status`        TINYINT         NOT NULL DEFAULT 0 COMMENT '0 草稿 / 1 待审 / 2 通过 / 3 驳回 / 4 下架',
    `reject_reason` VARCHAR(255)    DEFAULT NULL COMMENT '驳回/下架理由（理由留痕）',
    `deleted`       TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标，独立于 status',
    `create_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    `update_time`   DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_article_destination` (`destination_id`),
    KEY `idx_article_status` (`status`),
    KEY `idx_article_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '攻略表';

-- 关联行无逻辑删除语义：随攻略保存整体重建（删旧插新），标签逻辑删后历史行留库。
CREATE TABLE IF NOT EXISTS `article_tag` (
    `article_id` BIGINT UNSIGNED NOT NULL COMMENT '攻略',
    `tag_id`     BIGINT UNSIGNED NOT NULL COMMENT '标签',
    PRIMARY KEY (`article_id`, `tag_id`),
    KEY `idx_article_tag_tag` (`tag_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '攻略-标签关联表';

-- ---------------------------------------------------------------------------
-- 互动模块（interact）：like_record / collect_record / comment
-- ---------------------------------------------------------------------------
-- 点赞与收藏两表同构：uk(user_id, article_id) 唯一索引是唯一防重手段（不先查后插）；
-- 全库仅有的两张「取消即物理删行」的表——不设逻辑删除旗标，否则唯一索引无法持续防重。
CREATE TABLE IF NOT EXISTS `like_record` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '点赞人',
    `article_id`  BIGINT UNSIGNED NOT NULL COMMENT '被点赞攻略',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_like_user_article` (`user_id`, `article_id`),
    KEY `idx_like_article` (`article_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '点赞记录表（取消即删行）';

CREATE TABLE IF NOT EXISTS `collect_record` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '收藏人',
    `article_id`  BIGINT UNSIGNED NOT NULL COMMENT '被收藏攻略',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_collect_user_article` (`user_id`, `article_id`),
    KEY `idx_collect_article` (`article_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '收藏记录表（取消即删行）';

-- 一级评论：parent_id 建表即含、P0 恒空（P1 二级评论免迁移）；deleted 逻辑删旗标（行留库供后台溯源）。
-- 列表查询走 (article_id, create_time) 复合索引。
CREATE TABLE IF NOT EXISTS `comment` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `article_id`  BIGINT UNSIGNED NOT NULL COMMENT '所属攻略',
    `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '评论作者',
    `content`     VARCHAR(500)    NOT NULL COMMENT '评论内容（纯文本，trim 后 1–500 字符）',
    `parent_id`   BIGINT UNSIGNED DEFAULT NULL COMMENT '父评论（P0 恒空，P1 二级评论预留）',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发表时间',
    PRIMARY KEY (`id`),
    KEY `idx_comment_article_time` (`article_id`, `create_time`),
    KEY `idx_comment_user` (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '一级评论表';

-- ---------------------------------------------------------------------------
-- 轮播管理模块（H1）：carousel
-- ---------------------------------------------------------------------------
-- 后台动作的可执行对象选择器口径：target_type 只存 ARTICLE / DESTINATION 两值，
-- target_id 指向对应表主键，不存自由文本外链；图片可空，缺失时前台走占位图。
-- 排序值列建索引：首页轮播按 sort 升序取数。
CREATE TABLE IF NOT EXISTS `carousel` (
    `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    `img_url`     VARCHAR(255)    DEFAULT NULL COMMENT '轮播图相对 URL，可空（缺失前台走占位图）',
    `target_type` VARCHAR(20)     NOT NULL COMMENT '跳转目标类型：ARTICLE / DESTINATION',
    `target_id`   BIGINT UNSIGNED NOT NULL COMMENT '跳转目标主键',
    `sort`        INT             NOT NULL DEFAULT 0 COMMENT '排序值，升序',
    `status`      TINYINT         NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    `deleted`     TINYINT         NOT NULL DEFAULT 0 COMMENT '逻辑删除旗标',
    `create_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_carousel_sort` (`sort`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '首页轮播表';

