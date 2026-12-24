package com.travelshare.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

class PageResultTest {

    @Test
    void pageParamsAreNormalizedToBaseline() {
        assertThat(PageResult.normalizePageNum(null)).isEqualTo(1);
        assertThat(PageResult.normalizePageNum(0)).isEqualTo(1);
        assertThat(PageResult.normalizePageNum(-3)).isEqualTo(1);
        assertThat(PageResult.normalizePageNum(4)).isEqualTo(4);

        assertThat(PageResult.normalizePageSize(null)).isEqualTo(10);
        assertThat(PageResult.normalizePageSize(0)).isEqualTo(1);
        assertThat(PageResult.normalizePageSize(-1)).isEqualTo(1);
        assertThat(PageResult.normalizePageSize(51)).isEqualTo(50);
        assertThat(PageResult.normalizePageSize(50)).isEqualTo(50);
        assertThat(PageResult.normalizePageSize(20)).isEqualTo(20);
    }

    @Test
    void ofMapsIPageFields() {
        Page<String> page = new Page<>(2, 10, 25);
        page.setRecords(List.of("a", "b"));

        PageResult<String> result = PageResult.of(page);

        assertThat(result.getRecords()).containsExactly("a", "b");
        assertThat(result.getTotal()).isEqualTo(25);
        assertThat(result.getPages()).isEqualTo(3);
    }
}