package com.travelshare.article.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * article_tag 关联表操作：按 articleId 物理删除旧关联 + 批量插入新关联（HLD §3.2 剪裁 3：随攻略保存整体重建）。
 */
@Mapper
public interface ArticleTagMapper {

    /** 物理删除该攻略的全部旧标签关联。 */
    @Delete("DELETE FROM article_tag WHERE article_id = #{articleId}")
    int deleteByArticleId(@Param("articleId") Long articleId);

    /** 批量插入新关联；调用方保证 tagIds 非空且已去重（article_id + tag_id 为联合主键）。 */
    @Insert("<script>"
            + "INSERT INTO article_tag (article_id, tag_id) VALUES "
            + "<foreach collection='tagIds' item='tagId' separator=','>(#{articleId}, #{tagId})</foreach>"
            + "</script>")
    int insertBatch(@Param("articleId") Long articleId, @Param("tagIds") List<Long> tagIds);

    /** 快捷提交完整性校验：该攻略关联且标签未逻辑删除（tag.deleted = 0）的有效标签数量。 */
    @Select("SELECT COUNT(*) FROM article_tag at JOIN tag t ON t.id = at.tag_id AND t.deleted = 0 "
            + "WHERE at.article_id = #{articleId}")
    long countActiveTags(@Param("articleId") Long articleId);

    /** 该攻略全部关联标签 id（含标签已被逻辑删的历史关联行）。 */
    @Select("SELECT tag_id FROM article_tag WHERE article_id = #{articleId}")
    List<Long> selectTagIdsByArticleId(@Param("articleId") Long articleId);
}