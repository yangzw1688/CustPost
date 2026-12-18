package com.kaiyun.modules.project.dto;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.pagination.AdminPageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ManagementQuery extends AdminPageQuery {
    private String keyword = "";
    private String status = "";
    private Long insurerId;

    /** 规范化筛选文本，并限制关键字、状态及保险公司编号的取值。 */
    public void validate() {
        keyword = keyword == null ? "" : keyword.trim();
        status = status == null ? "" : status.trim();
        if (keyword.length() > 120 || status.length() > 24 || insurerId != null && insurerId <= 0) {
            throw new BusinessException(400, "查询条件不正确");
        }
    }
}
