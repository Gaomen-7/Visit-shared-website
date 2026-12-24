package com.travelshare.common;

import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;

/**
 * 统一分页返回体 {@code {records, total, pages}}（方案 §8.1 / GDD §0.5）。
 *
 * <p>入参侧统一走 {@link #normalizePageNum(Integer)} / {@link #normalizePageSize(Integer)}：
 * 默认 10 条、上限 50 条。
 */
public class PageResult<T> {

    public static final int DEFAULT_PAGE_NUM = 1;
    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 50;

    private List<T> records;
    private long total;
    private long pages;

    public PageResult() {
    }

    public PageResult(List<T> records, long total, long pages) {
        this.records = records;
        this.total = total;
        this.pages = pages;
    }

    public static <T> PageResult<T> of(IPage<T> page) {
        return new PageResult<>(page.getRecords(), page.getTotal(), page.getPages());
    }

    /** 页码归一：null 或小于 1 → 1。 */
    public static int normalizePageNum(Integer pageNum) {
        if (pageNum == null || pageNum < 1) {
            return DEFAULT_PAGE_NUM;
        }
        return pageNum;
    }

    /** 每页条数归一：null → 10；小于 1 → 1；大于 50 → 50。 */
    public static int normalizePageSize(Integer pageSize) {
        if (pageSize == null) {
            return DEFAULT_PAGE_SIZE;
        }
        if (pageSize < 1) {
            return 1;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    public List<T> getRecords() {
        return records;
    }

    public void setRecords(List<T> records) {
        this.records = records;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public long getPages() {
        return pages;
    }

    public void setPages(long pages) {
        this.pages = pages;
    }
}