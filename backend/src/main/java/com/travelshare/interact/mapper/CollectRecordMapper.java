package com.travelshare.interact.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.travelshare.interact.entity.CollectRecord;

/**
 * 收藏记录读写：插入靠 uk(user_id, article_id) 防重，取消按 (user_id, article_id) 物理删行。
 * 记录表的全部 CRUD 都由 BaseMapper 覆盖，本模块不额外定义 SQL。
 */
@Mapper
public interface CollectRecordMapper extends BaseMapper<CollectRecord> {
}
