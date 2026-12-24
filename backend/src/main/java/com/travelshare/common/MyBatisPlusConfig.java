package com.travelshare.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;

/**
 * MyBatis-Plus 插件装配：分页插件单页上限 50，对齐 NFR-03 / GDD §0.5 分页基线。
 *
 * <p>不启用乐观锁插件：状态迁移的乐观锁守卫是条件 UPDATE（affected 0 行即业务错误，GDD §0.1），
 * 不依赖 version 列。
 */
@Configuration
public class MyBatisPlusConfig {

    /** 单页最大条数（GDD §0.5 / NFR-03）。 */
    public static final long MAX_PAGE_SIZE = 50L;

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        pagination.setMaxLimit(MAX_PAGE_SIZE);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }
}