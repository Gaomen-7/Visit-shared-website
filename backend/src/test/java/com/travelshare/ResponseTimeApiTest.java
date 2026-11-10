package com.travelshare;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/**
 * V2 票 05：NFR-01（常规接口响应 &lt; 2 秒）与 NFR-02（看板聚合接口 &lt; 2 秒）的响应时间断言。
 *
 * <p><b>测量口径</b>：从客户端发起 HTTP 请求前起算，到完整响应体接收完成为止
 * （{@code TestRestTemplate#exchange} 前后取 {@link System#nanoTime()} 差值），
 * 含网络栈与 JSON 序列化开销，等价于用户感知延迟。不测 service 层内部耗时——
 * 那是实现细节，会给出偏乐观的数字。
 *
 * <p><b>余量策略</b>：判据原文阈值 = 2000 毫秒，断言值就用这个判据值，不调高也不调低。
 * 抗抖动靠采样口径而非放宽阈值：每个接口预热 1 次（排除首次请求的初始化开销）后连续采样
 * {@link #SAMPLES} 次，<b>结论以中位值为准</b>，单次毛刺既不会让测试随机失败，也不会被误读成
 * 「放宽了判据」。输出同时打印最小值 / 中位值 / 最大值，报告里能读到实测值与阈值两个数字。
 *
 * <p><b>数据规模</b>：每个用例自造固定条数夹具（{@link #FIXTURE_APPROVED} 篇前台可见 +
 * 其余四态各一篇），不依赖开发库 / 种子体量，因此明天重跑仍然是同一规模的结论。
 */
class ResponseTimeApiTest extends ArticleTestSupport {

    /** 判据原文阈值（SRS §4 NFR-01 / NFR-02）：2000 毫秒。 */
    private static final long THRESHOLD_MS = 2000;

    /** 采样次数：取中位值作结论，单次抖动不入判据。 */
    private static final int SAMPLES = 5;

    /** 固定夹具规模：前台可见攻略篇数（让列表分页与看板 TOP10 都有真实基数）。 */
    private static final int FIXTURE_APPROVED = 60;

    private static final String LIST_PATH = "/api/article/page?pageNum=1&pageSize=10";
    private static final String DASHBOARD_PATH = "/api/admin/stats/overview";

    @Test
    void regularReadPathsRespondWithinTwoSeconds() throws Exception {
        long articleId = prepareFixture();

        assertWithinThreshold("NFR-01 article list GET " + LIST_PATH,
                measure(() -> getWithToken(LIST_PATH, null)));
        assertWithinThreshold("NFR-01 article detail GET /api/article/" + articleId,
                measure(() -> getWithToken("/api/article/" + articleId, null)));
    }

    @Test
    void dashboardOverviewRespondsWithinTwoSeconds() throws Exception {
        prepareFixture();
        String admin = adminToken();

        assertWithinThreshold("NFR-02 dashboard overview GET " + DASHBOARD_PATH,
                measure(() -> getWithToken(DASHBOARD_PATH, admin)));
    }

    // ------------------------------------------------------------------ 夹具

    private long prepareFixture() throws Exception {
        long author = registerUser("perf_author");
        long firstArticleId = -1;
        for (int i = 0; i < FIXTURE_APPROVED; i++) {
            long id = insertApproved(author, String.format("性能夹具攻略-%02d", i), "2026-10-01 09:00:00");
            if (firstArticleId < 0) {
                firstArticleId = id;
            }
        }
        // 看板聚合不只看可见行：混入其余四态，让总数与五态分布都有真实基数。
        insertWithStatus(author, "性能夹具-草稿", DRAFT, null);
        insertWithStatus(author, "性能夹具-待审", PENDING, null);
        insertWithStatus(author, "性能夹具-驳回", REJECTED, "不合规");
        insertWithStatus(author, "性能夹具-下架", OFF, "已下架");
        return firstArticleId;
    }

    // -------------------------------------------------------------- 采样与断言

    @FunctionalInterface
    private interface HttpCall {
        ResponseEntity<String> run() throws Exception;
    }

    private record Stats(long min, long median, long max) {
    }

    private Stats measure(HttpCall call) throws Exception {
        // 预热一次：排除首次请求的连接建立 / 类加载 / 缓存冷启动开销，不作为结论样本。
        assertThat(call.run().getStatusCodeValue()).isEqualTo(200);

        List<Long> elapsed = new ArrayList<>();
        for (int i = 0; i < SAMPLES; i++) {
            long start = System.nanoTime();
            ResponseEntity<String> response = call.run();
            long millis = (System.nanoTime() - start) / 1_000_000;
            assertThat(response.getStatusCodeValue()).isEqualTo(200);
            elapsed.add(millis);
        }
        long[] sorted = elapsed.stream().mapToLong(Long::longValue).sorted().toArray();
        return new Stats(sorted[0], sorted[sorted.length / 2], sorted[sorted.length - 1]);
    }

    private void assertWithinThreshold(String label, Stats stats) {
        System.out.printf("[NFR-PERF] %s: min=%dms median=%dms max=%dms threshold=%dms%n",
                label, stats.min(), stats.median(), stats.max(), THRESHOLD_MS);
        assertThat(stats.median())
                .as("%s 中位响应时间 %d ms 超过判据阈值 %d ms（采样 min/median/max = %d/%d/%d ms，采样数 %d）",
                        label, stats.median(), THRESHOLD_MS,
                        stats.min(), stats.median(), stats.max(), SAMPLES)
                .isLessThan(THRESHOLD_MS);
    }
}
