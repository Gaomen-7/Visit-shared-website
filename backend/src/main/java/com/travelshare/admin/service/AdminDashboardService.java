package com.travelshare.admin.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.travelshare.admin.mapper.AdminDashboardMapper;
import com.travelshare.admin.vo.AdminDashboardOverviewVO;
import com.travelshare.admin.vo.ArticleStatusDistributionVO;
import com.travelshare.admin.vo.AdminTopArticleVO;
import com.travelshare.article.service.ArticleVisibility;

/**
 * 数据看板只读聚合（AD4，spec 实现定案 #9）。
 *
 * <p>口径：
 * <ul>
 *   <li>用户总数 = 全部未删除注册用户（含 ADMIN 与禁用者）。</li>
 *   <li>攻略总数 = 未删除全状态（管道视角五态都计）；五态分布之和恒等于该值。</li>
 *   <li>今日两项按服务器本地时区当日零点起的 create_time。</li>
 *   <li>TOP10 仅前台可见攻略，按最热公式排序。</li>
 * </ul>
 *
 * <p>纯只读：不产生任何写动作，也不走前台详情读路径（不会累加浏览量），误点无副作用。
 */
@Service
@Transactional(readOnly = true)
public class AdminDashboardService {

    private final AdminDashboardMapper adminDashboardMapper;

    public AdminDashboardService(AdminDashboardMapper adminDashboardMapper) {
        this.adminDashboardMapper = adminDashboardMapper;
    }

    public AdminDashboardOverviewVO overview() {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();

        long userTotal = adminDashboardMapper.countUndeletedUsers();
        long articleTotal = adminDashboardMapper.countUndeletedArticles();
        long todayNewUsers = adminDashboardMapper.countTodayNewUsers(todayStart);
        long todayNewArticles = adminDashboardMapper.countTodayNewArticles(todayStart);

        // COUNT 聚合无论表是否为空都返回一行，五个计数缺省为 0。
        ArticleStatusDistributionVO distribution = adminDashboardMapper.selectStatusDistribution();

        // 看板不按时间范围筛选：时间窗传空即维持原口径（实时、全量前台可见）。
        List<AdminTopArticleVO> topArticles =
                adminDashboardMapper.selectTopArticles(ArticleVisibility.APPROVED, null, null);

        return new AdminDashboardOverviewVO(userTotal, articleTotal, todayNewUsers,
                todayNewArticles, distribution, topArticles);
    }
}
