package com.kaiyun.modules.policy.service.impl;

import com.kaiyun.modules.auth.service.DataScope;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.modules.policy.entity.ServicePolicy;
import com.kaiyun.common.pagination.AdminListQuery;
import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.modules.policy.entity.ServicePolicyOperationLog;
import com.kaiyun.modules.policy.mapper.ServicePolicyMapper;
import com.kaiyun.modules.policy.mapper.ServicePolicyOperationLogMapper;
import com.kaiyun.modules.policy.service.ServicePolicyService;
import com.kaiyun.modules.policy.vo.MyPolicyVO;
import com.kaiyun.modules.policy.vo.PolicyOperationLogVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ServicePolicyServiceImpl implements ServicePolicyService {

    private final ServicePolicyMapper servicePolicyMapper;

    private final ServicePolicyOperationLogMapper
            servicePolicyOperationLogMapper;

    public ServicePolicyServiceImpl(
            ServicePolicyMapper servicePolicyMapper,
            ServicePolicyOperationLogMapper servicePolicyOperationLogMapper) {

        this.servicePolicyMapper = servicePolicyMapper;
        this.servicePolicyOperationLogMapper =
                servicePolicyOperationLogMapper;
    }

    @Override
    public List<ServicePolicy> list() {

        return servicePolicyMapper.selectList(
                new LambdaQueryWrapper<ServicePolicy>().apply(DataScope.current().projects("project_id"))
                        .orderByDesc(ServicePolicy::getCreateTime, ServicePolicy::getId)
        );
    }

    /** 先统计匹配保单并校正页码，再查询列表展示所需字段。 */
    @Override
    public AdminListPage<ServicePolicy> page(AdminListQuery query) {
        LambdaQueryWrapper<ServicePolicy> criteria = new LambdaQueryWrapper<ServicePolicy>()
                .apply(DataScope.current().projects("project_id"))
                .apply(!query.getPolicyNo().isEmpty(), "LOCATE(LOWER({0}), LOWER(policy_no)) > 0", query.getPolicyNo())
                .apply(!query.getInsuredName().isEmpty(), "LOCATE(LOWER({0}), LOWER(insured_name)) > 0", query.getInsuredName())
                .eq(!query.getStatus().isEmpty(), ServicePolicy::getStatus, query.getStatus())
                .ge(query.getFrom() != null, ServicePolicy::getCreateTime, query.getFromTime())
                .lt(query.getTo() != null, ServicePolicy::getCreateTime, query.getUntilTime());
        long total = servicePolicyMapper.selectCount(criteria);
        int page = query.pageWithin(total);
        criteria.select(ServicePolicy::getId, ServicePolicy::getPolicyNo, ServicePolicy::getProductName,
                ServicePolicy::getInsuredName, ServicePolicy::getApplicantName, ServicePolicy::getPremium,
                ServicePolicy::getStatus, ServicePolicy::getStartDate, ServicePolicy::getEndDate, ServicePolicy::getCreateTime)
                .orderByDesc(ServicePolicy::getCreateTime, ServicePolicy::getId)
                .last("LIMIT " + query.getSize() + " OFFSET " + query.offset(page));
        return new AdminListPage<>(page, total, servicePolicyMapper.selectList(criteria));
    }

    @Override
    public List<MyPolicyVO> listForPhone(String phone) {
        return servicePolicyMapper.selectList(forPhone(phone)
                .select(ServicePolicy::getId, ServicePolicy::getPolicyNo, ServicePolicy::getProductName,
                        ServicePolicy::getApplicantName, ServicePolicy::getInsuredName, ServicePolicy::getPremium,
                        ServicePolicy::getStatus, ServicePolicy::getStartDate, ServicePolicy::getEndDate)
                .orderByDesc(ServicePolicy::getCreateTime, ServicePolicy::getId))
                .stream().map(MyPolicyVO::new).collect(Collectors.toList());
    }

    /** 在校验投保人或被保人归属的同时锁定保单，避免病例提交期间项目归属被修改。 */
    @Override
    public Long lockOwnedPolicyProject(Long id, String phone) {
        if (id == null || id <= 0) throw new BusinessException(400, "请选择本人的保单");
        // 病例提交持有保单行锁，防止此时更改所属项目。
        ServicePolicy policy = servicePolicyMapper.selectOne(forPhone(phone)
                .eq(ServicePolicy::getId, id)
                .select(ServicePolicy::getId, ServicePolicy::getProjectId)
                .last("FOR UPDATE"));
        if (policy == null) {
            throw new BusinessException(400, "所选保单不可用，请从我的保单中重新选择");
        }
        return policy.getProjectId();
    }

    /** 使用统一的投保人或被保人手机号条件，保持我的保单和案件提交的归属规则一致。 */
    private LambdaQueryWrapper<ServicePolicy> forPhone(String phone) {
        return new LambdaQueryWrapper<ServicePolicy>()
                .and(query -> query.eq(ServicePolicy::getApplicantPhone, phone)
                        .or().eq(ServicePolicy::getInsuredPhone, phone));
    }

    @Override
    public ServicePolicy detail(Long id) {
        if (id == null || id <= 0) throw new BusinessException(400, "保单编号不正确");

        ServicePolicy policy =
                servicePolicyMapper.selectOne(new LambdaQueryWrapper<ServicePolicy>().eq(ServicePolicy::getId, id).apply(DataScope.current().projects("project_id")));

        if (policy == null) {
            throw new BusinessException(404, "保单不存在");
        }

        return policy;
    }

    @Override
    public List<PolicyOperationLogVO> operationLogList() {
        return servicePolicyOperationLogMapper.selectOverview();
    }

    @Override
    public List<ServicePolicyOperationLog> operationLogs(
            Long policyId) {
        if (policyId == null || policyId <= 0) throw new BusinessException(400, "保单编号不正确");

        return servicePolicyOperationLogMapper.selectList(
                new LambdaQueryWrapper<ServicePolicyOperationLog>()
                        .apply(DataScope.current().policies("policy_id"))
                        .eq(
                                ServicePolicyOperationLog::getPolicyId,
                                policyId
                        )
                        .orderByAsc(
                                ServicePolicyOperationLog::getCreateTime
                        )
        );
    }
}
