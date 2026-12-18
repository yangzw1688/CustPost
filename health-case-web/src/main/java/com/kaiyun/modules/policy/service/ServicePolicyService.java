package com.kaiyun.modules.policy.service;

import com.kaiyun.modules.policy.entity.ServicePolicy;
import com.kaiyun.common.pagination.AdminListQuery;
import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.modules.policy.entity.ServicePolicyOperationLog;
import com.kaiyun.modules.policy.vo.MyPolicyVO;
import com.kaiyun.modules.policy.vo.PolicyOperationLogVO;

import java.util.List;

public interface ServicePolicyService {

    /** 读取管理端兼容列表接口所需的完整保单集合。 */
    List<ServicePolicy> list();

    /** 按管理端查询条件分页读取保单。 */
    AdminListPage<ServicePolicy> page(AdminListQuery query);

    /** 查询指定手机号作为投保人或被保险人关联的保单。 */
    List<MyPolicyVO> listForPhone(String phone);

    /**
     * 在事务内锁住用户拥有的保单，返回当前项目编号。
     *
     * @param id 待用于提交案件的保单编号
     * @param phone 当前用户会话的手机号
     * @return 项目编号，历史保单未关联项目时返回空值
     */
    Long lockOwnedPolicyProject(Long id, String phone);

    /** 按有效保单编号读取保单，记录不存在时返回业务错误。 */
    ServicePolicy detail(Long id);

    /** 读取指定保单的操作历史。 */
    List<ServicePolicyOperationLog> operationLogs(Long policyId);

    /** 读取管理端保单操作记录总览。 */
    List<PolicyOperationLogVO> operationLogList();
}
