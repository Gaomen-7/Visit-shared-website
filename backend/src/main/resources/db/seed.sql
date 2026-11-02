-- P0 种子数据（开发库与测试库执行同一份）
-- 管理员仅经角色分配产生，不另设注册入口。口令均为 admin123 的 BCrypt 密文。
-- 用户不写死 id：开发库可能已有其他用户，按 username 唯一键判重后由自增分配，
-- 攻略行再用 username 子查询取作者 id，避免种子作者与既有用户 id 撞车。

-- ---------------------------------------------------------------------------
-- 时间口径（P1 数据分析演示）：种子时间不硬编码，整体平移进「当前往前 30 天」窗口
-- ---------------------------------------------------------------------------
-- 锚点 = 整组种子最晚的一刻（2026-10-14 09:00，id 16 下架样本），映射到 NOW() - 1 天；
-- 最早的一刻（2026-09-20 09:00，id 17 已删样本）随之落到 NOW() - 25 天，全部在近 30 天窗口内。
-- 四张带时间的种子表（article / like_record / collect_record / comment）共用这一个平移量，
-- 所以各行相对先后与间隔逐秒不变——最热名次、【最新】的同刻 id DESC 破缺样本都不受影响。
-- 重复执行时 ODKU 只按当次 NOW() 重新锚定，行数不翻倍：三个月后重放脚本也不会落回窗口外。
-- 种子用户行不写 create_time（走数据库默认值），本口径不涉及。
SET @seed_shift = TIMESTAMPDIFF(SECOND, '2026-10-14 09:00:00', NOW()) - 86400;

-- ---------------------------------------------------------------------------
-- interact 模块口径：计数列 = 记录行数（评论为未删行数），重跑幂等
-- ---------------------------------------------------------------------------
-- 12 篇前台可见攻略（id 1–12）的三个计数列恰好等于 like_record / collect_record / 未删 comment 的行数。
-- 互动记录行全部由 6 个种子旅行用户产生（xiaohai / shanye / alan / mumu / jiangyu / qingfeng），
-- 所以演示库里点赞、收藏、评论既有数、又有据，列表卡片与详情页的计数不再是空口数字。
-- 草稿(13) / 待审(14) / 驳回(15) / 下架(16) / 已逻辑删(17) 五个非可见样本三计数列全 0，且不产生任何记录行。
--
-- 幂等（开发库会被反复执行，测试库每个用例前也会重放）：
--   user / destination / tag / article / article_tag、like_record / collect_record、carousel 走 INSERT IGNORE
--   （主键或唯一键去重；点赞与收藏另有 uk(user_id, article_id) 天然防重，不先查后插）；
--   comment 给显式 id（1001–1030）并走 INSERT IGNORE（主键去重），不依赖自增——否则重跑会翻倍。
-- INSERT IGNORE 不会改写既有行，因此文件末尾把种子这 17 篇的计数列按真实记录行数重算一次，
-- 这样无论开发库此前是什么状态，落库后「计数列 = 记录行数」都成立，且重跑结果恒等。
-- 唯一的例外是 create_time：四张带时间的种子插入走 ODKU 只重写 create_time（见上方「时间口径」），
-- 其余列一律不动——既让旧开发库的时间收敛到近 30 天，又不会覆盖开发者改过的内容与状态。
--
-- 为什么是这组数字（名次保持，不是随手写的）：
-- 最热公式 = ORDER BY (like_count + collect_count) DESC, view_count DESC, id DESC。
-- 重写后的 like+collect 名次与原种子完全一致：
--   5 号 12 分（原 65）> 4 号 10 分（原 50）> 1/2/3/9 号同为 6 分（原同为 30，
--   view 500/800/800/600 把 3、2 排在 9、1 前，与 id DESC 组合得 3,2,9,1）
--   > 7 号 5 分（原 21）> 11 号 4 分（原 16）> 6 号 3 分（原 14）> 8 号 2 分（原 10）
--   > 10 号 1 分（原 8）> 12 号 0 分（原 5）。
-- 于是 sort=hot 的 id 序列恒为 [5,4,3,2,9,1,7,11,6,8,10,12]，重写前后不漂移。
-- 同时保留两个排序语义样本：
--   并列样本：like+collect 同为 6 分而 view 不同（id 1/2/3/9）；
--   最新破缺样本：id 10 与 11 的 create_time 相同（同一平移量，平移后仍同刻），sort=latest 时 11 排在 10 前。
INSERT IGNORE INTO `user` (`username`, `password`, `nickname`, `intro`, `role`, `status`, `deleted`)
VALUES ('admin', '$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW',
        '管理员', '系统预置管理员账号', 'ADMIN', 1, 0),
       ('traveler_xiaohai', '$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW',
        '小海', '常驻海边的旅行记录者', 'USER', 1, 0),
       ('traveler_shanye', '$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW',
        '山野', '偏爱高原与徒步路线', 'USER', 1, 0),
       ('traveler_alan', '$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW',
        '阿岚', '古城与街巷收集爱好者', 'USER', 1, 0),
       ('traveler_mumu', '$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW',
        '木木', '喜欢在城市与山野之间来回切换', 'USER', 1, 0),
       ('traveler_jiangyu', '$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW',
        '江雨', '擅长把行程排得松弛又省钱', 'USER', 1, 0),
       ('traveler_qingfeng', '$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW',
        '青枫', '常年带着相机在西南山区转悠', 'USER', 1, 0);

INSERT IGNORE INTO `destination` (`id`, `name`, `cover_img`, `intro`, `sort`, `deleted`)
VALUES (1, '三亚', NULL, '热带海滨，适合冬季避寒与亲子度假。', 1, 0),
       (2, '青岛', NULL, '红瓦绿树、碧海蓝天，老城区与海岸线都值得慢慢走。', 2, 0),
       (3, '云南', NULL, '从洱海到雪山，一条路线装下四季。', 3, 0),
       (4, '西藏', NULL, '高原风光与人文信仰的交汇之地。', 4, 0),
       (5, '成都', NULL, '慢生活、老街巷与麻辣鲜香。', 5, 0),
       (6, '西安', NULL, '十三朝古都，城墙内外都是故事。', 6, 0),
       (7, '厦门', NULL, '海岛小城，鼓浪屿与环岛路各有节奏。', 7, 0);

INSERT IGNORE INTO `tag` (`id`, `name`, `deleted`)
VALUES (1, '海岛', 0),
       (2, '美食', 0),
       (3, '徒步', 0),
       (4, '古城', 0),
       (5, '亲子', 0),
       (6, '摄影', 0),
       (7, '自驾', 0),
       (8, '省钱', 0),
       (9, '小众', 0),
       (10, '露营', 0);

SET @author_xiaohai = (SELECT `id` FROM `user` WHERE `username` = 'traveler_xiaohai');
SET @author_shanye = (SELECT `id` FROM `user` WHERE `username` = 'traveler_shanye');
SET @author_alan = (SELECT `id` FROM `user` WHERE `username` = 'traveler_alan');

-- 互动行用的 6 位种子旅行用户句柄：u1–u3 即上面 3 位作者，u4–u6 为新增的互动用户；
-- 一律用 username 子查询取 id，不写死数字 id（开发库可能已有其他用户占用自增段）。
SET @u1 = @author_xiaohai;
SET @u2 = @author_shanye;
SET @u3 = @author_alan;
SET @u4 = (SELECT `id` FROM `user` WHERE `username` = 'traveler_mumu');
SET @u5 = (SELECT `id` FROM `user` WHERE `username` = 'traveler_jiangyu');
SET @u6 = (SELECT `id` FROM `user` WHERE `username` = 'traveler_qingfeng');

-- 12 篇前台可见攻略（id 1–12）+ 5 个非可见样本（id 13 草稿 / 14 待审 / 15 驳回 / 16 下架 / 17 已逻辑删）。
-- 三个计数列的值见下：1→4/2/4、2→3/3/3、3→4/2/4、4→5/5/5、5→6/6/6、6→2/1/1、7→3/2/2、8→1/1/1、
-- 9→3/3/3、10→1/0/0、11→2/2/1、12→0/0/0；13–17 全 0/0/0。每一份计数后面都有等量的记录行（见文件末尾）。
-- 该组数值保持最热公式的名次关系，并留下两处排序语义样本：
--   「like+collect 同为 6 分而 view 不同」的并列对（id 1/2/3/9）；
--   id 10 / 11 的 create_time 相同（2026-10-10 09:00:00），用来演示「最新」排序的 id DESC 破缺；
-- id 1 的 content 含 <span> 标签而 content_text 不含，用来演示「搜 span 不命中」。
INSERT IGNORE INTO `article` (`id`, `user_id`, `destination_id`, `title`, `content`, `content_text`,
                              `cover_img`, `days`, `cost`, `view_count`, `like_count`, `collect_count`,
                              `comment_count`, `status`, `reject_reason`, `deleted`, `create_time`)
VALUES
    (1, @author_xiaohai, 1, '三亚五日自由行',
     '<p>从抵达凤凰机场开始，五天时间足够把三亚的海湾慢慢走完。</p><h3>行程安排</h3><ul><li>第一天：三亚湾看日落</li><li>第二天：蜈支洲岛浮潜</li><li>第三天：亚龙湾亲子沙滩</li></ul><p><span class="highlight">建议避开正午暴晒，清晨和傍晚最适合拍照。</span></p>',
     '从抵达凤凰机场开始，五天时间足够把三亚的海湾慢慢走完。行程安排：第一天三亚湾看日落；第二天蜈支洲岛浮潜；第三天亚龙湾亲子沙滩。建议避开正午暴晒，清晨和傍晚最适合拍照。',
     NULL, 5, 3200, 500, 4, 2, 4, 2, NULL, 0, DATE_ADD('2026-10-01 09:00:00', INTERVAL @seed_shift SECOND)),
    (2, @author_shanye, 2, '青岛老城区漫步',
     '<p>从栈桥一路走到信号山，红瓦屋顶在坡道之间层层叠叠。</p><p>劈柴院适合中午觅食，傍晚再去小麦岛看海。</p>',
     '从栈桥一路走到信号山，红瓦屋顶在坡道之间层层叠叠。劈柴院适合中午觅食，傍晚再去小麦岛看海。',
     NULL, 3, 1800, 800, 3, 3, 3, 2, NULL, 0, DATE_ADD('2026-10-02 09:00:00', INTERVAL @seed_shift SECOND)),
    (3, @author_alan, 3, '洱海环湖骑行',
     '<p>环洱海一圈约一百二十公里，分成两天骑完最舒服。</p><p>喜洲古镇的早晨安静，双廊的日落值得等。</p>',
     '环洱海一圈约一百二十公里，分成两天骑完最舒服。喜洲古镇的早晨安静，双廊的日落值得等。',
     NULL, 4, 2400, 800, 4, 2, 4, 2, NULL, 0, DATE_ADD('2026-10-03 09:00:00', INTERVAL @seed_shift SECOND)),
    (4, @author_xiaohai, 4, '拉萨八廓街慢行',
     '<p>抵达拉萨先休息一天适应海拔，再开始八廓街的转经路线。</p><p>清晨的八廓街光线柔和，傍晚大昭寺广场人最多。</p>',
     '抵达拉萨先休息一天适应海拔，再开始八廓街的转经路线。清晨的八廓街光线柔和，傍晚大昭寺广场人最多。',
     NULL, 6, 4200, 1200, 5, 5, 5, 2, NULL, 0, DATE_ADD('2026-10-04 09:00:00', INTERVAL @seed_shift SECOND)),
    (5, @author_shanye, 5, '成都巷子美食地图',
     '<p>从玉林路吃到建设巷，一天安排四顿也不嫌多。</p><p>推荐早上锅盔、中午冒菜、下午甜水面、晚上火锅。</p>',
     '从玉林路吃到建设巷，一天安排四顿也不嫌多。推荐早上锅盔、中午冒菜、下午甜水面、晚上火锅。',
     NULL, 3, 1500, 2000, 6, 6, 6, 2, NULL, 0, DATE_ADD('2026-10-05 09:00:00', INTERVAL @seed_shift SECOND)),
    (6, @author_alan, 6, '西安城墙内外',
     '<p>城墙骑行一小时可以绕完一圈，永宁门上下城最方便。</p><p>回民街适合尝小吃，想看安静的古城就去书院门。</p>',
     '城墙骑行一小时可以绕完一圈，永宁门上下城最方便。回民街适合尝小吃，想看安静的古城就去书院门。',
     NULL, 4, 2200, 300, 2, 1, 1, 2, NULL, 0, DATE_ADD('2026-10-06 09:00:00', INTERVAL @seed_shift SECOND)),
    (7, @author_xiaohai, 7, '厦门鼓浪屿散步',
     '<p>鼓浪屿适合不带地图地走，巷子尽头常常就是海。</p><p>避开龙头路的人流，往内厝澳方向走会更安静。</p>',
     '鼓浪屿适合不带地图地走，巷子尽头常常就是海。避开龙头路的人流，往内厝澳方向走会更安静。',
     NULL, 3, 1900, 450, 3, 2, 2, 2, NULL, 0, DATE_ADD('2026-10-07 09:00:00', INTERVAL @seed_shift SECOND)),
    (8, @author_shanye, 3, '滇西北自驾',
     '<p>从大理出发经沙溪到丽江，山路多但路况整体不错。</p><p>每天安排两段驾驶即可，留出时间在村子里闲逛。</p>',
     '从大理出发经沙溪到丽江，山路多但路况整体不错。每天安排两段驾驶即可，留出时间在村子里闲逛。',
     NULL, 7, 5000, 220, 1, 1, 1, 2, NULL, 0, DATE_ADD('2026-10-08 09:00:00', INTERVAL @seed_shift SECOND)),
    (9, @author_alan, 3, '丽江古城夜色',
     '<p>古城白天游客多，夜里反而能听见流水声。</p><p>从四方街往五一街走，越往里越安静。</p>',
     '古城白天游客多，夜里反而能听见流水声。从四方街往五一街走，越往里越安静。',
     NULL, 4, 2600, 600, 3, 3, 3, 2, NULL, 0, DATE_ADD('2026-10-09 09:00:00', INTERVAL @seed_shift SECOND)),
    (10, @author_xiaohai, 5, '成都近郊露营',
     '<p>龙泉山一带的营地周末需要提前预约，工作日更清净。</p><p>带一件薄外套，山里夜里降温明显。</p>',
     '龙泉山一带的营地周末需要提前预约，工作日更清净。带一件薄外套，山里夜里降温明显。',
     NULL, 2, 800, 150, 1, 0, 0, 2, NULL, 0, DATE_ADD('2026-10-10 09:00:00', INTERVAL @seed_shift SECOND)),
    (11, @author_shanye, 6, '西安近郊徒步',
     '<p>秦岭北麓的浅山路线半天可以走完，适合周末轻装。</p><p>雨后路滑，建议穿防滑鞋并带登山杖。</p>',
     '秦岭北麓的浅山路线半天可以走完，适合周末轻装。雨后路滑，建议穿防滑鞋并带登山杖。',
     NULL, 2, 900, 260, 2, 2, 1, 2, NULL, 0, DATE_ADD('2026-10-10 09:00:00', INTERVAL @seed_shift SECOND)),
    (12, @author_alan, 7, '厦门环岛路骑行',
     '<p>环岛路从会展中心到曾厝垵一段最好骑，海风一路相随。</p><p>傍晚出发可以顺路看日落，注意避开节假日车流。</p>',
     '环岛路从会展中心到曾厝垵一段最好骑，海风一路相随。傍晚出发可以顺路看日落，注意避开节假日车流。',
     NULL, 2, 700, 100, 0, 0, 0, 2, NULL, 0, DATE_ADD('2026-10-12 09:00:00', INTERVAL @seed_shift SECOND)),
    (13, @author_xiaohai, 4, '未完成的西北环线',
     '<p>路线还在整理中，先把几个想去的点记下来。</p>',
     '路线还在整理中，先把几个想去的点记下来。',
     NULL, NULL, NULL, 0, 0, 0, 0, 0, NULL, 0, DATE_ADD('2026-10-12 10:00:00', INTERVAL @seed_shift SECOND)),
    (14, @author_shanye, 3, '喀纳斯秋色记录',
     '<p>照片还在整理，先提交审核占个位置。</p>',
     '照片还在整理，先提交审核占个位置。',
     NULL, 5, 3600, 0, 0, 0, 0, 1, NULL, 0, DATE_ADD('2026-10-13 09:00:00', INTERVAL @seed_shift SECOND)),
    (15, @author_alan, 1, '低价团购物避坑指南',
     '<p>标题很吸引人，但正文夹带了明显的购物链接。</p>',
     '标题很吸引人，但正文夹带了明显的购物链接。',
     NULL, 3, 1200, 0, 0, 0, 0, 3, '正文含广告导流内容，请修改后重新提交', 0, DATE_ADD('2026-10-13 10:00:00', INTERVAL @seed_shift SECOND)),
    (16, @author_xiaohai, 2, '网红打卡地实测',
     '<p>实地走访后发现描述与实际情况有较大出入。</p>',
     '实地走访后发现描述与实际情况有较大出入。',
     NULL, 2, 600, 40, 0, 0, 0, 4, '内容与事实不符，已下架', 0, DATE_ADD('2026-10-14 09:00:00', INTERVAL @seed_shift SECOND)),
    (17, @author_shanye, 5, '已删除的旧稿',
     '<p>这是一篇已经被作者逻辑删除的旧稿。</p>',
     '这是一篇已经被作者逻辑删除的旧稿。',
     NULL, 2, 500, 12, 0, 0, 0, 2, NULL, 1, DATE_ADD('2026-09-20 09:00:00', INTERVAL @seed_shift SECOND))
AS new
ON DUPLICATE KEY UPDATE create_time = new.create_time;

INSERT IGNORE INTO `article_tag` (`article_id`, `tag_id`)
VALUES (1, 2), (1, 5), (1, 6),
       (2, 4), (2, 6),
       (3, 3), (3, 6),
       (4, 3), (4, 4),
       (5, 2), (5, 8),
       (6, 2), (6, 4),
       (7, 1), (7, 6),
       (8, 7), (8, 9),
       (9, 4), (9, 6),
       (10, 5), (10, 10),
       (11, 3), (11, 9),
       (12, 1), (12, 7),
       (13, 9),
       (14, 6),
       (15, 8),
       (16, 6),
       (17, 4);


-- ---------------------------------------------------------------------------
-- 互动记录行（interact）：计数列 = 记录行数，全部由 6 个种子旅行用户产生
-- ---------------------------------------------------------------------------
-- 点赞记录：共 34 行，每篇行数 = 该篇 like_count；
-- INSERT IGNORE + uk(user_id, article_id) 保证重跑不重复。
INSERT IGNORE INTO `like_record` (`user_id`, `article_id`, `create_time`) VALUES
    (@u1, 1, DATE_ADD('2026-10-05 10:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 1, DATE_ADD('2026-10-05 11:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 1, DATE_ADD('2026-10-05 12:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 1, DATE_ADD('2026-10-05 13:00:00', INTERVAL @seed_shift SECOND)),
    (@u1, 2, DATE_ADD('2026-10-05 14:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 2, DATE_ADD('2026-10-05 15:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 2, DATE_ADD('2026-10-05 16:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 3, DATE_ADD('2026-10-05 17:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 3, DATE_ADD('2026-10-05 18:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 3, DATE_ADD('2026-10-05 19:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 3, DATE_ADD('2026-10-06 10:00:00', INTERVAL @seed_shift SECOND)),
    (@u1, 4, DATE_ADD('2026-10-06 11:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 4, DATE_ADD('2026-10-06 12:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 4, DATE_ADD('2026-10-06 13:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 4, DATE_ADD('2026-10-06 14:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 4, DATE_ADD('2026-10-06 15:00:00', INTERVAL @seed_shift SECOND)),
    (@u1, 5, DATE_ADD('2026-10-06 16:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 5, DATE_ADD('2026-10-06 17:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 5, DATE_ADD('2026-10-06 18:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 5, DATE_ADD('2026-10-06 19:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 5, DATE_ADD('2026-10-07 10:00:00', INTERVAL @seed_shift SECOND)),
    (@u6, 5, DATE_ADD('2026-10-07 11:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 6, DATE_ADD('2026-10-07 12:00:00', INTERVAL @seed_shift SECOND)),
    (@u6, 6, DATE_ADD('2026-10-07 13:00:00', INTERVAL @seed_shift SECOND)),
    (@u1, 7, DATE_ADD('2026-10-07 14:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 7, DATE_ADD('2026-10-07 15:00:00', INTERVAL @seed_shift SECOND)),
    (@u6, 7, DATE_ADD('2026-10-07 16:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 8, DATE_ADD('2026-10-07 17:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 9, DATE_ADD('2026-10-07 18:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 9, DATE_ADD('2026-10-07 19:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 9, DATE_ADD('2026-10-08 10:00:00', INTERVAL @seed_shift SECOND)),
    (@u6, 10, DATE_ADD('2026-10-08 11:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 11, DATE_ADD('2026-10-08 12:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 11, DATE_ADD('2026-10-08 13:00:00', INTERVAL @seed_shift SECOND))
AS new
ON DUPLICATE KEY UPDATE create_time = new.create_time;

-- 收藏记录：共 27 行，每篇行数 = 该篇 collect_count；同构，同样靠唯一索引去重。
INSERT IGNORE INTO `collect_record` (`user_id`, `article_id`, `create_time`) VALUES
    (@u1, 1, DATE_ADD('2026-10-05 13:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 1, DATE_ADD('2026-10-05 14:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 2, DATE_ADD('2026-10-05 15:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 2, DATE_ADD('2026-10-05 16:00:00', INTERVAL @seed_shift SECOND)),
    (@u6, 2, DATE_ADD('2026-10-05 17:00:00', INTERVAL @seed_shift SECOND)),
    (@u1, 3, DATE_ADD('2026-10-05 18:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 3, DATE_ADD('2026-10-05 19:00:00', INTERVAL @seed_shift SECOND)),
    (@u1, 4, DATE_ADD('2026-10-06 10:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 4, DATE_ADD('2026-10-06 11:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 4, DATE_ADD('2026-10-06 12:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 4, DATE_ADD('2026-10-06 13:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 4, DATE_ADD('2026-10-06 14:00:00', INTERVAL @seed_shift SECOND)),
    (@u1, 5, DATE_ADD('2026-10-06 15:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 5, DATE_ADD('2026-10-06 16:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 5, DATE_ADD('2026-10-06 17:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 5, DATE_ADD('2026-10-06 18:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 5, DATE_ADD('2026-10-06 19:00:00', INTERVAL @seed_shift SECOND)),
    (@u6, 5, DATE_ADD('2026-10-07 10:00:00', INTERVAL @seed_shift SECOND)),
    (@u1, 6, DATE_ADD('2026-10-07 11:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 7, DATE_ADD('2026-10-07 12:00:00', INTERVAL @seed_shift SECOND)),
    (@u6, 7, DATE_ADD('2026-10-07 13:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 8, DATE_ADD('2026-10-07 14:00:00', INTERVAL @seed_shift SECOND)),
    (@u2, 9, DATE_ADD('2026-10-07 15:00:00', INTERVAL @seed_shift SECOND)),
    (@u3, 9, DATE_ADD('2026-10-07 16:00:00', INTERVAL @seed_shift SECOND)),
    (@u5, 9, DATE_ADD('2026-10-07 17:00:00', INTERVAL @seed_shift SECOND)),
    (@u1, 11, DATE_ADD('2026-10-07 18:00:00', INTERVAL @seed_shift SECOND)),
    (@u4, 11, DATE_ADD('2026-10-07 19:00:00', INTERVAL @seed_shift SECOND))
AS new
ON DUPLICATE KEY UPDATE create_time = new.create_time;

-- 一级评论：共 30 行，每篇行数 = 该篇 comment_count；
-- 显式 id 1001–1030 + INSERT IGNORE（主键去重），不依赖自增，重跑不翻倍。
-- parent_id 全 NULL（P0 只有一级评论）、deleted 全 0（未删行数即可见评论数）。
INSERT IGNORE INTO `comment` (`id`, `article_id`, `user_id`, `content`, `parent_id`, `deleted`, `create_time`) VALUES
    (1001, 1, @u1, '三亚湾的日落确实值得等，建议提前半小时到占位置。', NULL, 0, DATE_ADD('2026-10-05 10:00:00', INTERVAL @seed_shift SECOND)),
    (1002, 1, @u3, '蜈支洲岛浮潜看到很多鱼，面镜自己带会更卫生。', NULL, 0, DATE_ADD('2026-10-05 11:00:00', INTERVAL @seed_shift SECOND)),
    (1003, 1, @u5, '亚龙湾沙滩人少一些，带孩子会很舒服。', NULL, 0, DATE_ADD('2026-10-05 12:00:00', INTERVAL @seed_shift SECOND)),
    (1004, 1, @u6, '避开正午这条太真实了，中午出去十分钟就晒化了。', NULL, 0, DATE_ADD('2026-10-05 13:00:00', INTERVAL @seed_shift SECOND)),
    (1005, 2, @u2, '栈桥到信号山这段上坡不少，穿运动鞋会轻松些。', NULL, 0, DATE_ADD('2026-10-05 14:00:00', INTERVAL @seed_shift SECOND)),
    (1006, 2, @u4, '劈柴院的锅贴值得一试，避开午高峰去不用排队。', NULL, 0, DATE_ADD('2026-10-05 15:00:00', INTERVAL @seed_shift SECOND)),
    (1007, 2, @u6, '小麦岛傍晚人很多，想拍空景要早点去。', NULL, 0, DATE_ADD('2026-10-05 16:00:00', INTERVAL @seed_shift SECOND)),
    (1008, 3, @u1, '分两天骑完比一天舒服太多，中间在喜洲住一晚刚好。', NULL, 0, DATE_ADD('2026-10-05 17:00:00', INTERVAL @seed_shift SECOND)),
    (1009, 3, @u3, '双廊的日落确实好看，就是要等很久。', NULL, 0, DATE_ADD('2026-10-05 18:00:00', INTERVAL @seed_shift SECOND)),
    (1010, 3, @u5, '环湖风大，记得带件防风外套。', NULL, 0, DATE_ADD('2026-10-05 19:00:00', INTERVAL @seed_shift SECOND)),
    (1011, 3, @u6, '早上喜洲古镇几乎没人，拍照很干净。', NULL, 0, DATE_ADD('2026-10-06 10:00:00', INTERVAL @seed_shift SECOND)),
    (1012, 4, @u1, '第一天真的别乱跑，不舒服就多喝水多休息。', NULL, 0, DATE_ADD('2026-10-06 11:00:00', INTERVAL @seed_shift SECOND)),
    (1013, 4, @u2, '八廓街清晨的光线太好了，随手一拍都好看。', NULL, 0, DATE_ADD('2026-10-06 12:00:00', INTERVAL @seed_shift SECOND)),
    (1014, 4, @u4, '大昭寺广场傍晚人挤人，包背在前面更安心。', NULL, 0, DATE_ADD('2026-10-06 13:00:00', INTERVAL @seed_shift SECOND)),
    (1015, 4, @u5, '转经跟着人流顺时针走就行，不用问路。', NULL, 0, DATE_ADD('2026-10-06 14:00:00', INTERVAL @seed_shift SECOND)),
    (1016, 4, @u6, '布达拉宫要提前预约，别到了才发现没票。', NULL, 0, DATE_ADD('2026-10-06 15:00:00', INTERVAL @seed_shift SECOND)),
    (1017, 5, @u1, '玉林路那家冒菜排了四十分钟，味道确实值。', NULL, 0, DATE_ADD('2026-10-06 16:00:00', INTERVAL @seed_shift SECOND)),
    (1018, 5, @u2, '甜水面第一次吃，甜辣的口感很上头。', NULL, 0, DATE_ADD('2026-10-06 17:00:00', INTERVAL @seed_shift SECOND)),
    (1019, 5, @u3, '建设巷晚上人多，火锅记得先排号。', NULL, 0, DATE_ADD('2026-10-06 18:00:00', INTERVAL @seed_shift SECOND)),
    (1020, 5, @u4, '锅盔要趁热吃，凉了就不脆了。', NULL, 0, DATE_ADD('2026-10-06 19:00:00', INTERVAL @seed_shift SECOND)),
    (1021, 5, @u5, '一天四顿我试过，最后是扶着墙回酒店的。', NULL, 0, DATE_ADD('2026-10-07 10:00:00', INTERVAL @seed_shift SECOND)),
    (1022, 5, @u6, '建议把火锅放到最后一顿，前面留点肚子。', NULL, 0, DATE_ADD('2026-10-07 11:00:00', INTERVAL @seed_shift SECOND)),
    (1023, 6, @u4, '城墙骑行一小时刚好，风大的时候有点吃力。', NULL, 0, DATE_ADD('2026-10-07 12:00:00', INTERVAL @seed_shift SECOND)),
    (1024, 7, @u2, '内厝澳那边确实安静，巷子尽头就是海。', NULL, 0, DATE_ADD('2026-10-07 13:00:00', INTERVAL @seed_shift SECOND)),
    (1025, 7, @u5, '龙头路别赶节假日去，人挤得走不动路。', NULL, 0, DATE_ADD('2026-10-07 14:00:00', INTERVAL @seed_shift SECOND)),
    (1026, 8, @u1, '沙溪那一晚住得最舒服，村子入夜很安静。', NULL, 0, DATE_ADD('2026-10-07 15:00:00', INTERVAL @seed_shift SECOND)),
    (1027, 9, @u3, '夜里的丽江才像古城，白天实在太吵。', NULL, 0, DATE_ADD('2026-10-07 16:00:00', INTERVAL @seed_shift SECOND)),
    (1028, 9, @u4, '从五一街往里走确实越来越静，适合慢慢逛。', NULL, 0, DATE_ADD('2026-10-07 17:00:00', INTERVAL @seed_shift SECOND)),
    (1029, 9, @u6, '四方街晚上有篝火，可以站着看一会儿。', NULL, 0, DATE_ADD('2026-10-07 18:00:00', INTERVAL @seed_shift SECOND)),
    (1030, 11, @u5, '雨后秦岭那条路是真的滑，登山杖救了我一命。', NULL, 0, DATE_ADD('2026-10-07 19:00:00', INTERVAL @seed_shift SECOND))
AS new
ON DUPLICATE KEY UPDATE create_time = new.create_time;

-- 收口：把种子这 17 篇（id 1–17：12 篇前台可见 + 5 篇非通过态样本）的三个计数列按真实记录行数重算一次。
-- 开发库里这 17 行是旧种子（更大计数），INSERT IGNORE 不会改写既有行，因此必须在这里收敛；
-- 测试库每轮从零重放，重算结果与上面手写的计数一致，重跑恒等。
UPDATE `article` a
SET a.like_count    = (SELECT COUNT(*) FROM `like_record` l WHERE l.article_id = a.id),
    a.collect_count = (SELECT COUNT(*) FROM `collect_record` c WHERE c.article_id = a.id),
    a.comment_count = (SELECT COUNT(*) FROM `comment` m WHERE m.article_id = a.id AND m.deleted = 0)
WHERE a.id BETWEEN 1 AND 17;

-- ---------------------------------------------------------------------------
-- 轮播种子（H1）：2–3 条启用项，覆盖 ARTICLE / DESTINATION 两种 target_type
-- ---------------------------------------------------------------------------
-- 显式主键 + INSERT IGNORE 幂等（重跑行数不翻倍、结果恒等）；
-- img_url 一律留空走占位图——不往仓库引入任何图片二进制文件，演示时经后台上传真实图片。
-- 目标指向种子攻略（id 1 / 5）与种子目的地（id 1），全部启用且未删。
INSERT IGNORE INTO `carousel` (`id`, `img_url`, `target_type`, `target_id`, `sort`, `status`, `deleted`)
VALUES (1, NULL, 'ARTICLE', 1, 1, 1, 0),
       (2, NULL, 'DESTINATION', 1, 2, 1, 0),
       (3, NULL, 'ARTICLE', 5, 3, 1, 0);

