package com.demo.cicd.common.page;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.function.Function;

/**
 * 统一分页响应。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> {

    private List<T> list;
    private long total;
    private int page;
    private int size;
    private boolean hasNext;

    public static <T> PageResult<T> of(List<T> list, long total, int page, int size) {
        boolean hasNext = (long) page * size < total;
        return new PageResult<>(list, total, page, size, hasNext);
    }

    public <R> PageResult<R> map(Function<T, R> mapper) {
        List<R> mapped = list.stream().map(mapper).toList();
        return new PageResult<>(mapped, total, page, size, hasNext);
    }
}
