package com.travelshare.admin.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.travelshare.admin.dto.DestinationSaveRequest;
import com.travelshare.admin.vo.AdminDestinationVO;
import com.travelshare.article.entity.Article;
import com.travelshare.article.mapper.ArticleMapper;
import com.travelshare.common.BizException;
import com.travelshare.destination.entity.Destination;
import com.travelshare.destination.mapper.DestinationMapper;

/**
 * 后台目的地维护（DST1，spec 实现定案 #7）：全量列表、新增、编辑、带删除保护的逻辑删。
 *
 * <p>口径：
 * <ul>
 *   <li>后台全集：列表含已逻辑删除的目的地并带标注，不分页。</li>
 *   <li>判重在「未删除范围」应用层完成：{@code @TableLogic} 让查重只命中未删行，
 *       因此与已逻辑删除的同名目的地不冲突，名字可复用。</li>
 *   <li>删除保护：目的地仍挂着未删除攻略时拒绝删除（400），提示先处理攻略；
 *       空目的地逻辑删只置 {@code deleted = 1}，前台一切入口（选项列表 / 详情）同步消失。</li>
 * </ul>
 */
@Service
public class AdminDestinationService {

    private static final int MAX_NAME_LENGTH = 50;
    private static final int MAX_INTRO_LENGTH = 500;
    private static final int MAX_COVER_URL_LENGTH = 255;

    private final DestinationMapper destinationMapper;
    private final ArticleMapper articleMapper;

    public AdminDestinationService(DestinationMapper destinationMapper, ArticleMapper articleMapper) {
        this.destinationMapper = destinationMapper;
        this.articleMapper = articleMapper;
    }

    /** 全量列表：含已删标注，按 sort ASC、并列 id ASC。 */
    public List<AdminDestinationVO> list() {
        return destinationMapper.selectAdminList();
    }

    /** 新增目的地：未删除范围判重，同名 400；落库后立即出现在前台选项与发布表单。 */
    @Transactional
    public AdminDestinationVO create(DestinationSaveRequest request) {
        String name = normalizeName(request.getName());
        String intro = normalizeIntro(request.getIntro());
        String coverImg = normalizeCoverImg(request.getCoverImg());
        int sort = request.getSort() == null ? 0 : request.getSort();
        requireNameAvailable(name, null);

        Destination destination = new Destination();
        destination.setName(name);
        destination.setIntro(intro);
        destination.setCoverImg(coverImg);
        destination.setSort(sort);
        destinationMapper.insert(destination);
        return toVO(destinationMapper.selectById(destination.getId()));
    }

    /** 编辑：目的地须未删；未删除范围判重（排除自身），同名 400。 */
    @Transactional
    public AdminDestinationVO update(Long id, DestinationSaveRequest request) {
        Destination existing = requireActiveDestination(id);
        String name = normalizeName(request.getName());
        String intro = normalizeIntro(request.getIntro());
        String coverImg = normalizeCoverImg(request.getCoverImg());
        int sort = request.getSort() == null ? 0 : request.getSort();
        requireNameAvailable(name, id);

        destinationMapper.update(null, new LambdaUpdateWrapper<Destination>()
                .eq(Destination::getId, id)
                .set(Destination::getName, name)
                .set(Destination::getIntro, intro)
                .set(Destination::getCoverImg, coverImg)
                .set(Destination::getSort, sort));
        existing.setName(name);
        existing.setIntro(intro);
        existing.setCoverImg(coverImg);
        existing.setSort(sort);
        return toVO(existing);
    }

    /** 逻辑删：删除保护——仍有未删除攻略时 400；空目的地置 deleted=1，行留库。 */
    @Transactional
    public void delete(Long id) {
        requireActiveDestination(id);
        long activeArticles = articleMapper.selectCount(new LambdaQueryWrapper<Article>()
                .eq(Article::getDestinationId, id));
        if (activeArticles > 0) {
            throw new BizException(400, "该目的地仍有未删除的攻略，请先处理攻略后再删除");
        }
        if (destinationMapper.deleteById(id) == 0) {
            throw new BizException(400, "目的地不存在或已删除");
        }
    }

    private Destination requireActiveDestination(Long id) {
        if (id == null) {
            throw new BizException(400, "缺少目的地 id");
        }
        // selectById 走逻辑删过滤：已删目的地在这里即视为不存在。
        Destination destination = destinationMapper.selectById(id);
        if (destination == null) {
            throw new BizException(400, "目的地不存在或已删除");
        }
        return destination;
    }

    /** {@code @TableLogic} 自动追加 deleted = 0，查重只落在未删除范围。 */
    private void requireNameAvailable(String name, Long excludeId) {
        LambdaQueryWrapper<Destination> wrapper = new LambdaQueryWrapper<Destination>()
                .eq(Destination::getName, name);
        if (excludeId != null) {
            wrapper.ne(Destination::getId, excludeId);
        }
        if (destinationMapper.selectCount(wrapper) > 0) {
            throw new BizException(400, "目的地名称已存在");
        }
    }

    private String normalizeName(String name) {
        if (name == null) {
            throw new BizException(400, "目的地名称不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            throw new BizException(400, "目的地名称不能为空");
        }
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new BizException(400, "目的地名称长度不能超过 " + MAX_NAME_LENGTH + " 个字符");
        }
        return trimmed;
    }

    private String normalizeIntro(String intro) {
        String trimmed = trimToNull(intro);
        if (trimmed != null && trimmed.length() > MAX_INTRO_LENGTH) {
            throw new BizException(400, "目的地简介长度不能超过 " + MAX_INTRO_LENGTH + " 个字符");
        }
        return trimmed;
    }

    private String normalizeCoverImg(String coverImg) {
        String trimmed = trimToNull(coverImg);
        if (trimmed != null && trimmed.length() > MAX_COVER_URL_LENGTH) {
            throw new BizException(400, "封面图地址长度不能超过 " + MAX_COVER_URL_LENGTH + " 个字符");
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private AdminDestinationVO toVO(Destination destination) {
        return new AdminDestinationVO(destination.getId(), destination.getName(),
                destination.getCoverImg(), destination.getIntro(), destination.getSort(),
                destination.getDeleted(), destination.getCreateTime());
    }
}
