package com.kaiyun.modules.cases.controller;

import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.cases.service.ServiceRecordService;
import com.kaiyun.modules.cases.vo.ClaimPushCaseVO;
import com.kaiyun.modules.project.service.ProjectService;
import com.kaiyun.mq.CasePushQueue;
import lombok.Value;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;
import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.CASE_PUSH;

@RestController
@RequestMapping("/api/service-record/claim-push")
public class CasePushController {
    private final CasePushQueue queue;
    private final ServiceRecordService records;
    private final ProjectService projects;

    public CasePushController(CasePushQueue queue, ServiceRecordService records, ProjectService projects) {
        this.queue = queue;
        this.records = records;
        this.projects = projects;
    }

    /** 返回赔案推送任务概览及队列是否已配置的状态，供管理端展示操作入口。 */
    @GetMapping
    @RequiresFeature(CASE_PUSH)
    public Result<Overview> overview() {
        return Result.success(new Overview(queue.isConfigured(), records.listClaimPushCases()));
    }

    /**
     * 为选中的有效案件提交手动推送任务。返回实际进入队列的数量，投递结果需查询任务状态。
     *
     * @param ids 要提交的案件编号，单次支持 1 至 100 个
     * @param request 管理端鉴权及操作审计上下文
     * @return 新建的推送任务数量
     */
    @PostMapping
    @Audited(AuditAction.CASE_PUSH)
    @RequiresFeature(CASE_PUSH)
    public Result<Integer> enqueue(@RequestBody List<Long> ids, HttpServletRequest request) {
        requireReceiver();
        if (ids == null || ids.isEmpty() || ids.size() > 100 || ids.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new BusinessException(400, "每次请选择 1 至 100 个有效案件");
        }
        List<Long> existing = records.existingCaseIds(ids);
        if (existing.size() != ids.stream().distinct().count()) throw new BusinessException(404, "部分案件不存在或不在授权范围");
        projects.validatePush(existing);
        int count = queue.enqueue(existing);
        PlatformOperationLog.result(request, "赔案批量推送", null, null);
        PlatformOperationLog.details(request, "新增任务 " + count + " 条；案件ID="
                + ids.stream().distinct().map(String::valueOf).collect(Collectors.joining(",")));
        return Result.success(count);
    }

    /** 将指定案件最近一条处于失败状态的任务重新排队。 */
    @PostMapping("/{caseId}/retry")
    @Audited(AuditAction.CASE_RETRY)
    @RequiresFeature(CASE_PUSH)
    public Result<Void> retry(@PathVariable long caseId, HttpServletRequest request) {
        return requeue(caseId, null, request);
    }

    /** 按创建时间倒序返回指定案件最近 100 条推送任务。 */
    @GetMapping("/{caseId}/tasks")
    @RequiresFeature(CASE_PUSH)
    public Result<List<CasePushQueue.PushRecord>> history(@PathVariable long caseId) {
        requireVisible(caseId);
        return Result.success(queue.history(caseId));
    }

    /** 以案件编号和规范 UUID 定位失败任务，保留原任务编号并安排重新投递。 */
    @PostMapping("/{caseId}/tasks/{taskId}/retry")
    @Audited(AuditAction.CASE_RETRY)
    @RequiresFeature(CASE_PUSH)
    public Result<Void> retryTask(@PathVariable long caseId, @PathVariable String taskId, HttpServletRequest request) {
        try {
            if (!java.util.UUID.fromString(taskId).toString().equals(taskId)) throw new IllegalArgumentException();
        } catch (IllegalArgumentException error) { throw new BusinessException(400, "推送任务编号不正确"); }
        return requeue(caseId, taskId, request);
    }

    /** 统一校验队列配置与任务状态，并记录重试操作。 */
    private Result<Void> requeue(long caseId, String taskId, HttpServletRequest request) {
        requireReceiver();
        PlatformOperationLog.result(request, "案件/" + caseId, null, null);
        requireVisible(caseId);
        if (!queue.retry(caseId, taskId)) throw new BusinessException(409, "只有失败的任务可以重试");
        if (taskId != null) PlatformOperationLog.details(request, "推送任务 " + taskId);
        return Result.success();
    }

    private void requireVisible(long id) {
        if (records.existingCaseIds(java.util.Collections.singletonList(id)).isEmpty()) throw new BusinessException(404, "案件不存在");
    }

    /** 在接收方或所选队列尚未配置时拒绝新推送及手动重试。 */
    private void requireReceiver() {
        if (!queue.isConfigured()) throw new BusinessException(503, "请先配置赔案推送接收方和所选队列连接");
    }

    @Value
    public static class Overview {
        boolean configured;
        List<ClaimPushCaseVO> rows;
    }
}
