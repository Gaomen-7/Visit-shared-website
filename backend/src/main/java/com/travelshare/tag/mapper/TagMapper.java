package com.travelshare.tag.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.tag.entity.Tag;
import com.travelshare.tag.vo.TagOptionVO;

@Mapper
public interface TagMapper extends BaseMapper<Tag> {

    /** 详情页标签：只取未逻辑删的标签，按 id 升序。 */
    @Select("SELECT t.id, t.name FROM tag t"
            + " INNER JOIN article_tag atg ON atg.tag_id = t.id"
            + " WHERE atg.article_id = #{articleId} AND t.deleted = 0"
            + " ORDER BY t.id ASC")
    List<TagOptionVO> selectByArticleId(@Param("articleId") Long articleId);
}
