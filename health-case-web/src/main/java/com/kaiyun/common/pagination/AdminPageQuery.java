package com.kaiyun.common.pagination;

import lombok.Data;

@Data
public class AdminPageQuery {
    private int page = 1;
    private int size = 10;

    /** 将分页大小限制在 1 到 100 之间，统一列表接口的查询范围。 */
    public int getSize() {
        return Math.max(1, Math.min(size, 100));
    }

    /** 按总数校正请求页码，结果为空时返回第一页。 */
    public int pageWithin(long total) {
        int pageSize = getSize();
        return (int) Math.max(1, Math.min(page, (total + pageSize - 1) / pageSize));
    }

    /** 按校正后的页码计算数据库查询偏移量。 */
    public long offset(int page) {
        return (page - 1L) * getSize();
    }
}
