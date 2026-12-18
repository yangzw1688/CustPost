package com.kaiyun.modules.project.controller;

import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.project.dto.ManagementInputs.AssignmentInput;
import com.kaiyun.modules.project.dto.ManagementInputs.ProjectInput;
import com.kaiyun.modules.project.dto.ManagementQuery;
import com.kaiyun.modules.project.service.ProjectService;
import com.kaiyun.modules.project.vo.ManagementViews.LinkedCase;
import com.kaiyun.modules.project.vo.ManagementViews.LinkedPolicy;
import com.kaiyun.modules.project.vo.ManagementViews.Project;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.PROJECT_ASSIGN;
import static com.kaiyun.modules.auth.service.AdminFeature.PROJECT_CASES;
import static com.kaiyun.modules.auth.service.AdminFeature.PROJECT_EDIT;
import static com.kaiyun.modules.auth.service.AdminFeature.PROJECT_POLICIES;
import static com.kaiyun.modules.auth.service.AdminFeature.PROJECT_VIEW;
import static com.kaiyun.modules.auth.service.AdminModules.CASES;
import static com.kaiyun.modules.auth.service.AdminModules.POLICY;
import static com.kaiyun.modules.auth.service.AdminModules.PROJECT;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {
    private final ProjectService service;
    private final AdminPermissionService permissions;

    public ProjectController(ProjectService service, AdminPermissionService permissions) {
        this.service = service;
        this.permissions = permissions;
    }

    /** 按关键字、状态及保险公司等条件分页查询项目。 */
    @RequiresFeature(PROJECT_VIEW)
    @GetMapping
    public Result<AdminListPage<Project>> page(ManagementQuery query, HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        return Result.success(service.page(query));
    }

    /** 读取项目资料、所属保险公司以及关联业务数量。 */
    @RequiresFeature(PROJECT_VIEW)
    @GetMapping("/{id}")
    public Result<Project> detail(@PathVariable long id, HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        return Result.success(service.detail(id));
    }

    /** 新增项目并记录创建结果与归属信息。 */
    @PostMapping
    @Audited(AuditAction.PROJECT_SAVE)
    @RequiresFeature(PROJECT_EDIT)
    public Result<Project> create(@RequestBody ProjectInput input, HttpServletRequest request) {
        return save(null, input, request);
    }

    /** 按提交版本更新项目资料，已有业务关联时按服务层规则保护归属。 */
    @PutMapping("/{id}")
    @Audited(AuditAction.PROJECT_SAVE)
    @RequiresFeature(PROJECT_EDIT)
    public Result<Project> update(@PathVariable long id, @RequestBody ProjectInput input, HttpServletRequest request) {
        return save(id, input, request);
    }

    /** 统一执行项目保存并写入审计目标及变更摘要。 */
    private Result<Project> save(Long id, ProjectInput input, HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        Project value = service.save(id, input);
        PlatformOperationLog.result(request, "项目/" + value.getCode(), value.getVersion(), null);
        PlatformOperationLog.details(request, "状态=" + value.getStatus() + "；保险公司ID=" + value.getInsurerId());
        return Result.success(value);
    }

    /** 查询项目已关联保单。请求可分配列表时，还需保单分配权限。 */
    @RequiresFeature(PROJECT_POLICIES)
    @GetMapping("/{id}/policies")
    public Result<AdminListPage<LinkedPolicy>> policies(@PathVariable long id,
            @RequestParam(defaultValue = "false") boolean available, ManagementQuery query,
            HttpServletRequest request) {
        if (available) {
            permissions.requireFeature(request, PROJECT_ASSIGN);
        }
        return Result.success(service.policies(id, query, available));
    }

    /** 将选中的合格保单关联到指定项目，返回已在该项目下的请求保单数量。 */
    @PutMapping("/{id}/policies")
    @Audited(AuditAction.PROJECT_ASSIGN)
    @RequiresFeature(PROJECT_ASSIGN)
    public Result<Integer> assign(@PathVariable long id, @RequestBody AssignmentInput input,
            HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        permissions.requireModule(request, POLICY);
        int count = service.assign(id, input.getPolicyIds());
        PlatformOperationLog.result(request, "项目/" + id, null, null);
        PlatformOperationLog.details(request, "关联保单 " + count + " 份");
        return Result.success(count);
    }

    /** 按当前项目归属分页查询相关案件，需要项目和案件查看权限。 */
    @RequiresFeature(PROJECT_CASES)
    @GetMapping("/{id}/cases")
    public Result<AdminListPage<LinkedCase>> cases(@PathVariable long id, ManagementQuery query,
            HttpServletRequest request) {
        permissions.requireModule(request, PROJECT);
        permissions.requireModule(request, CASES);
        return Result.success(service.cases(id, query));
    }
}
