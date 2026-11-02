package com.travelshare.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.travelshare.admin.service.AdminAnalysisService;
import com.travelshare.admin.vo.AnalysisActiveHourVO;
import com.travelshare.admin.vo.AnalysisDestinationRankVO;
import com.travelshare.admin.vo.AnalysisOverviewVO;
import com.travelshare.admin.vo.AnalysisTagCloudVO;
import com.travelshare.admin.vo.AnalysisTopArticlesVO;
import com.travelshare.admin.vo.AnalysisTrendVO;
import com.travelshare.common.Result;

/**
 * 数据分析接口（ADMIN 档，纯只读）。
 *
 * <p>前缀 {@code /api/admin/analysis/*} 是本模块定案项，与 P0 看板的
 * {@code /api/admin/stats/*} 并列而不复用——前缀一旦对外发布就难改。
 * 时间范围查询参数 {@code range} 的语义由 {@link AdminAnalysisService} 统一解析；
 * 非法取值 400，不静默回落。
 */
@RestController
@RequestMapping("/api/admin/analysis")
public class AdminAnalysisController {

    private final AdminAnalysisService adminAnalysisService;

    public AdminAnalysisController(AdminAnalysisService adminAnalysisService) {
        this.adminAnalysisService = adminAnalysisService;
    }

    /** 趋势折线：攻略发布量与注册用户数按天分桶；后续维度票追加曲线。 */
    @GetMapping("/trend")
    public Result<AnalysisTrendVO> trend(
            @RequestParam(value = "range", required = false) String range) {
        return Result.ok(adminAnalysisService.trend(range));
    }

    /** 总览：内容维度 + 用户维度 + 互动率 + 内容画像块（标签种类数 / 覆盖目的地数）。 */
    @GetMapping("/overview")
    public Result<AnalysisOverviewVO> overview(
            @RequestParam(value = "range", required = false) String range) {
        return Result.ok(adminAnalysisService.overview(range));
    }

    /** 热门攻略 TOP10：仅前台可见 + 最热公式，按所选时间范围筛选。 */
    @GetMapping("/topArticles")
    public Result<AnalysisTopArticlesVO> topArticles(
            @RequestParam(value = "range", required = false) String range) {
        return Result.ok(adminAnalysisService.topArticles(range));
    }

    /** 标签词云：仅前台可见攻略的标签计数（标签未逻辑删），TOP 30，每项 {name, value}。 */
    @GetMapping("/tagCloud")
    public Result<AnalysisTagCloudVO> tagCloud(
            @RequestParam(value = "range", required = false) String range) {
        return Result.ok(adminAnalysisService.tagCloud(range));
    }

    /** 目的地热度：仅前台可见攻略按 destination_id 计数 DESC、并列 id ASC，TOP 10。 */
    @GetMapping("/destinationRank")
    public Result<AnalysisDestinationRankVO> destinationRank(
            @RequestParam(value = "range", required = false) String range) {
        return Result.ok(adminAnalysisService.destinationRank(range));
    }

    /** 发布时段热力：仅前台可见攻略 create_time 的「周几 × 小时」7×24 交叉计数，受 range 约束。 */
    @GetMapping("/activeHour")
    public Result<AnalysisActiveHourVO> activeHour(
            @RequestParam(value = "range", required = false) String range) {
        return Result.ok(adminAnalysisService.activeHour(range));
    }
}
