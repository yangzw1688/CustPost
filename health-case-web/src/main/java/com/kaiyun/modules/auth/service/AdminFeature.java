package com.kaiyun.modules.auth.service;

import lombok.Getter;

import static com.kaiyun.modules.auth.service.AdminModules.*;

@Getter
public enum AdminFeature {
    DASHBOARD_VIEW(DASHBOARD, "查看数据统计"),
    CASE_VIEW(CASES, "查看案件列表"),
    CASE_MAINTAIN(CASES, "案件进度维护"),
    CASE_REVIEW(CASES, "领款人审核"),
    CASE_PAY(CASES, "确认线下赔付"),
    CASE_PAID(CASES, "查看已赔付台账"),
    CASE_SETTLEMENT_EXPORT(CASES, "导出赔付结算账单", CASE_PAID),
    CASE_SETTLEMENT_RECONCILE(CASES, "核对赔付结算账单", CASE_PAID),
    CASE_SETTLEMENT_CONFIRM(CASES, "确认、归档及撤销结算批次", CASE_SETTLEMENT_RECONCILE),
    CASE_PUSH(CASES, "赔案推送与重试"),
    CASE_IMAGES(CASES, "查看理赔影像"),
    POLICY_VIEW(POLICY, "保单列表与查询"),
    POLICY_MAINTAIN(POLICY, "提交保单变更"),
    POLICY_REVIEW(POLICY, "审核保单变更"),
    POLICY_IMPORT(POLICY, "导入保单"),
    POLICY_EXPORT(POLICY, "导出保单"),
    POLICY_LOG(POLICY, "查看保单操作记录"),
    POLICY_PARTNER_BIND(POLICY, "绑定合作保单归属"),
    POLICY_PARTNER_EXPORT(POLICY, "生成合作方脱敏保单"),
    PROJECT_VIEW(PROJECT, "查看项目"),
    PROJECT_EDIT(PROJECT, "新增与编辑项目", PROJECT_VIEW),
    PROJECT_POLICIES(PROJECT, "查看项目关联保单", PROJECT_VIEW, POLICY_VIEW),
    PROJECT_ASSIGN(PROJECT, "分配项目保单", PROJECT_POLICIES),
    PROJECT_CASES(PROJECT, "查看项目关联案件", PROJECT_VIEW, CASE_VIEW),
    INSURER_VIEW(PROJECT, "查看保险公司"),
    INSURER_EDIT(PROJECT, "新增与编辑保险公司", INSURER_VIEW),
    INSURER_CONNECTION(PROJECT, "查看与编辑对接配置", INSURER_VIEW),
    INSURER_PUSH_HISTORY(PROJECT, "查看保险公司推送记录", INSURER_VIEW, CASE_PUSH),
    PLATFORM_VIEW(PLATFORM, "查看平台列表"),
    PLATFORM_ROLES(PLATFORM, "查看角色说明"),
    PLATFORM_LOG(PLATFORM, "查看平台操作日志"),
    UI_PAGES(PLATFORM, "编辑与预览用户端页面"),
    UI_PUBLISH(PLATFORM, "发布、下线与删除页面", UI_PAGES),
    UI_ASSETS(PLATFORM, "管理图片素材"),
    USER_VIEW(USERS, "查看用户列表与详情"),
    USER_POLICIES(USERS, "查看用户关联保单", USER_VIEW, POLICY_VIEW),
    USER_CASES(USERS, "查看用户关联案件", USER_VIEW, CASE_VIEW);

    private final String module;
    private final String label;
    private final AdminFeature[] requires;

    AdminFeature(String module, String label, AdminFeature... requires) {
        this.module = module;
        this.label = label;
        this.requires = requires;
    }
}
