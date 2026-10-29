package com.travelshare.common;

import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;

/**
 * 分页返回体：{@code records / total / pages}（方案 §8.1 统一约定）。
 */
public class PageResult<T> {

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
