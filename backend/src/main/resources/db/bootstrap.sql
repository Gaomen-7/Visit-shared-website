-- ============================================================================
-- 运行时引导种子（仅管理员账号）——供 Spring Boot 测试初始化与首次启动引导使用
-- 路径：backend/src/main/resources/db/bootstrap.sql
-- 说明：application-test.yml 的 spring.sql.init.data-locations 指向本文件，
--       只为现有集成测试提供 admin 登录账号；验收级演示数据见同目录 seed.sql，
--       seed.sql 不挂入任何 Spring 启动初始化，需手动导入到开发库 travel_share。
-- 前置条件：已执行 schema.sql 建库建表。
-- 管理员仅经角色分配产生，不另设注册入口。口令 admin / admin123 的 BCrypt 密文。
-- 幂等：INSERT IGNORE 可重复执行。
-- ============================================================================
INSERT IGNORE INTO `user` (`id`, `username`, `password`, `nickname`, `intro`, `role`, `status`, `deleted`)
VALUES (1, 'admin', '$2a$10$uGxE/nHHi76asx/0lf/wNuGC8SL.Sa2SjvKh2eIjdXqLc2X0/.9jW',
        '管理员', '系统预置管理员账号', 'ADMIN', 1, 0);