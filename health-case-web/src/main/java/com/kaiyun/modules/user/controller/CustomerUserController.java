package com.kaiyun.modules.user.controller;

import com.kaiyun.common.pagination.AdminListPage;
import com.kaiyun.common.web.Result;
import com.kaiyun.modules.auth.service.AdminPermissionService;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.user.dto.UserQuery;
import com.kaiyun.modules.user.service.CustomerUserService;
import com.kaiyun.modules.user.vo.CustomerUserVO;
import com.kaiyun.modules.user.vo.UserCaseVO;
import com.kaiyun.modules.user.vo.UserPolicyVO;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.USER_CASES;
import static com.kaiyun.modules.auth.service.AdminFeature.USER_POLICIES;
import static com.kaiyun.modules.auth.service.AdminFeature.USER_VIEW;
import static com.kaiyun.modules.auth.service.AdminModules.*;

@RestController
@RequestMapping("/api/users")
public class CustomerUserController {
    private final CustomerUserService service;
    private final AdminPermissionService permissions;

    public CustomerUserController(CustomerUserService service, AdminPermissionService permissions) {
        this.service = service; this.permissions = permissions;
    }

    /** 按查询条件分页返回用户及保单、案件关联数量。 */
    @GetMapping
    @RequiresFeature(USER_VIEW)
    public Result<AdminListPage<CustomerUserVO>> page(UserQuery query, HttpServletRequest request) {
        permissions.requireModule(request, USERS);
        return Result.success(service.page(query));
    }

    /** 按手机号返回用户档案与业务汇总，用于管理端用户详情。 */
    @GetMapping("/{phone}")
    @RequiresFeature(USER_VIEW)
    public Result<CustomerUserVO> detail(@PathVariable String phone, HttpServletRequest request) {
        permissions.requireModule(request, USERS);
        return Result.success(service.detail(phone));
    }

    /** 在用户关联保单权限及其前置权限生效时，分页查询指定用户的投保及被保记录。 */
    @GetMapping("/{phone}/policies")
    @RequiresFeature(USER_POLICIES)
    public Result<AdminListPage<UserPolicyVO>> policies(@PathVariable String phone, UserQuery query, HttpServletRequest request) {
        permissions.requireModule(request, USERS);
        permissions.requireModule(request, POLICY);
        return Result.success(service.policies(phone, query));
    }

    /** 在用户关联案件权限及其前置权限生效时，分页查询指定用户的服务记录。 */
    @GetMapping("/{phone}/cases")
    @RequiresFeature(USER_CASES)
    public Result<AdminListPage<UserCaseVO>> cases(@PathVariable String phone, UserQuery query, HttpServletRequest request) {
        permissions.requireModule(request, USERS);
        permissions.requireModule(request, CASES);
        return Result.success(service.cases(phone, query));
    }
}
