package com.kaiyun.common.pagination;

import lombok.Data;

@Data
public class AdminPageQuery {
    private int page = 1;
    private int size = 10;

    public int getSize() {
        return Math.max(1, Math.min(size, 100));
    }

    public int pageWithin(long total) {
        int pageSize = getSize();
        return (int) Math.max(1, Math.min(page, (total + pageSize - 1) / pageSize));
    }

    public long offset(int page) {
        return (page - 1L) * getSize();
    }
}
