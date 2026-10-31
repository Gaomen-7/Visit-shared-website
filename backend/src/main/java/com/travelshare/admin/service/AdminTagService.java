package com.travelshare.admin.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.travelshare.admin.vo.AdminTagVO;
import com.travelshare.common.BizException;
import com.travelshare.tag.entity.Tag;
import com.travelshare.tag.mapper.TagMapper;

/**
 * 后台标签维护（AD3，spec 实现定案 #6）：全量列表、新增、改名、逻辑删。
 *
 * <p>口径：
 * <ul>
 *   <li>后台全集：列表含已逻辑删除的标签并带标注，不分页（选项型小数据集）。</li>
 *   <li>判重在「未删除范围」应用层完成：{@code @TableLogic} 让查重只命中未删行，
 *       因此与已逻辑删除的同名标签不冲突，名字可复用。</li>
 *   <li>逻辑删只置 {@code deleted = 1}，{@code article_tag} 历史关联行留库不清理；
 *       前台发布表单选项与攻略详情展示因过滤 {@code deleted = 0} 而同步消失。</li>
 * </ul>
 */
@Service
public class AdminTagService {

    private static final int MAX_NAME_LENGTH = 30;

    private final TagMapper tagMapper;

    public AdminTagService(TagMapper tagMapper) {
        this.tagMapper = tagMapper;
    }

    /** 全量列表：含已删标注，按 id 升序。 */
    public List<AdminTagVO> list() {
        return tagMapper.selectAdminList();
    }

    /** 新增标签：未删除范围判重，同名 400。 */
    @Transactional
    public AdminTagVO create(String name) {
        String normalized = normalizeName(name);
        requireNameAvailable(normalized, null);

        Tag tag = new Tag();
        tag.setName(normalized);
        tagMapper.insert(tag);
        return toVO(tagMapper.selectById(tag.getId()));
    }

    /** 改名：标签须未删；未删除范围判重（排除自身），同名 400。 */
    @Transactional
    public AdminTagVO rename(Long id, String name) {
        Tag tag = requireActiveTag(id);
        String normalized = normalizeName(name);
        requireNameAvailable(normalized, id);

        tagMapper.update(null, new LambdaUpdateWrapper<Tag>()
                .eq(Tag::getId, id)
                .set(Tag::getName, normalized));
        tag.setName(normalized);
        return toVO(tag);
    }

    /** 逻辑删：行留库（{@code deleted = 1}），已删 / 不存在一律业务错误。 */
    @Transactional
    public void delete(Long id) {
        requireActiveTag(id);
        if (tagMapper.deleteById(id) == 0) {
            throw new BizException(400, "标签不存在或已删除");
        }
    }

    private Tag requireActiveTag(Long id) {
        if (id == null) {
            throw new BizException(400, "缺少标签 id");
        }
        // selectById 走逻辑删过滤：已删标签在这里即视为不存在。
        Tag tag = tagMapper.selectById(id);
        if (tag == null) {
            throw new BizException(400, "标签不存在或已删除");
        }
        return tag;
    }

    /** {@code @TableLogic} 自动追加 deleted = 0，查重只落在未删除范围。 */
    private void requireNameAvailable(String name, Long excludeId) {
        LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<Tag>().eq(Tag::getName, name);
        if (excludeId != null) {
            wrapper.ne(Tag::getId, excludeId);
        }
        if (tagMapper.selectCount(wrapper) > 0) {
            throw new BizException(400, "标签名称已存在");
        }
    }

    private String normalizeName(String name) {
        if (name == null) {
            throw new BizException(400, "标签名称不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            throw new BizException(400, "标签名称不能为空");
        }
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new BizException(400, "标签名称长度不能超过 " + MAX_NAME_LENGTH + " 个字符");
        }
        return trimmed;
    }

    private AdminTagVO toVO(Tag tag) {
        return new AdminTagVO(tag.getId(), tag.getName(), tag.getDeleted(), tag.getCreateTime());
    }
}
