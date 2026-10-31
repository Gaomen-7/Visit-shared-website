package com.travelshare.tag.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.admin.vo.AdminTagVO;
import com.travelshare.tag.entity.Tag;
import com.travelshare.tag.vo.TagOptionVO;

@Mapper
public interface TagMapper extends BaseMapper<Tag> {

    /**
     * 后台标签全量列表（AD3）：后台全集原则——不过滤 {@code deleted}，
     * 已逻辑删除的标签也留在列表里并带旗标供溯源，按 id 升序。
     */
    @Select("SELECT id, name, deleted, create_time AS createTime FROM tag ORDER BY id ASC")
    List<AdminTagVO> selectAdminList();

    /** 详情页标签：只取未逻辑删的标签，按 id 升序。 */
    @Select("SELECT t.id, t.name FROM tag t"
            + " INNER JOIN article_tag atg ON atg.tag_id = t.id"
            + " WHERE atg.article_id = #{articleId} AND t.deleted = 0"
            + " ORDER BY t.id ASC")
    List<TagOptionVO> selectByArticleId(@Param("articleId") Long articleId);

    /** 作者直接重投时读取既有标签（只算未逻辑删的）。 */
    @Select("SELECT atg.tag_id FROM article_tag atg"
            + " INNER JOIN tag t ON t.id = atg.tag_id"
            + " WHERE atg.article_id = #{articleId} AND t.deleted = 0"
            + " ORDER BY atg.tag_id ASC")
    List<Long> selectActiveTagIds(@Param("articleId") Long articleId);

    /** 标签关联随保存整体重建（删旧插新）；行本身无逻辑删除语义。 */
    @Delete("DELETE FROM article_tag WHERE article_id = #{articleId}")
    int deleteRelations(@Param("articleId") Long articleId);

    /** 只把仍然有效（未逻辑删）的标签写入关联：标签逻辑删后不再入新关联。 */
    @Insert("<script>"
            + "INSERT INTO article_tag (article_id, tag_id) VALUES "
            + "<foreach collection='tagIds' item='tagId' separator=','>"
            + "(#{articleId}, #{tagId})"
            + "</foreach>"
            + "</script>")
    int insertRelations(@Param("articleId") Long articleId, @Param("tagIds") List<Long> tagIds);

    /** 过掉已逻辑删除的标签 id，保持输入顺序去重后返回。 */
    @Select("<script>"
            + "SELECT t.id FROM tag t WHERE t.deleted = 0 AND t.id IN "
            + "<foreach collection='tagIds' item='tagId' open='(' separator=',' close=')'>"
            + "#{tagId}"
            + "</foreach>"
            + " ORDER BY t.id ASC"
            + "</script>")
    List<Long> selectExistingActiveIds(@Param("tagIds") List<Long> tagIds);
}
