package com.travelshare.interact.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * like_record 操作（HLD §3.2 剪裁 2：无 deleted 列，「取消」即物理删行，靠 uk_user_article 持续防重）。
 */
@Mapper
public interface LikeRecordMapper {

    /** 插入点赞记录；并发重复由 uk_user_article 唯一索引抛 DuplicateKeyException 兜底。 */
    @Insert("INSERT INTO like_record (user_id, article_id, create_time) VALUES (#{userId}, #{articleId}, NOW())")
    int insert(@Param("userId") Long userId, @Param("articleId") Long articleId);

    /** 物理删除点赞记录；返回受影响行数，0 表示未点赞。 */
    @Delete("DELETE FROM like_record WHERE user_id = #{userId} AND article_id = #{articleId}")
    int delete(@Param("userId") Long userId, @Param("articleId") Long articleId);
}