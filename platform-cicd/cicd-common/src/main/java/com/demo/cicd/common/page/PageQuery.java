package com.demo.cicd.common.page;

import lombok.Data;

/**
 * 分页请求。sort 白名单由各接口声明，调用方负责校验。
 */
@Data
public class PageQuery {

    private Integer page = 1;
    private Integer size = 20;
    private String sort;

    public int getPage() {
        return page == null || page < 1 ? 1 : page;
    }

    public int getSize() {
        if (size == null || size < 1) {
            return 20;
        }
        return Math.min(size, 100);
    }

    public long getOffset() {
        return (long) (getPage() - 1) * getSize();
    }
}
