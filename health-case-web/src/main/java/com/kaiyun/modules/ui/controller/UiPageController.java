package com.kaiyun.modules.ui.controller;

import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.ui.dto.UiPageDocument;
import com.kaiyun.modules.ui.service.UiPageService;
import lombok.Data;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.UI_PAGES;
import static com.kaiyun.modules.auth.service.AdminFeature.UI_PUBLISH;

@RestController
@RequestMapping("/api/ui/pages")
public class UiPageController {
    private final UiPageService pages;
    public UiPageController(UiPageService pages) {
        this.pages = pages;
    }

    /** 读取管理端页面目录及草稿、发布版本，供编辑器展示。 */
    @GetMapping
    @RequiresFeature(UI_PAGES)
    public Result<List<UiPageService.Summary>> list() {
        return Result.success(pages.list());
    }

    /** 按唯一页面标识创建草稿，返回新页面的管理端详情。 */
    @PostMapping
    @Audited(AuditAction.PAGE_CREATE)
    @RequiresFeature(UI_PAGES)
    public Result<UiPageService.Detail> create(@RequestBody PageInput input, HttpServletRequest request) {
        UiPageService.Detail result = pages.create(input.getSlug(), input.getDocument());
        PlatformOperationLog.result(request, result.getSlug(), result.getVersion(), result.getPublishedVersion());
        return Result.success(result);
    }

    /** 读取草稿内容与发布版本，供编辑器加载。 */
    @GetMapping("/{slug}")
    @RequiresFeature(UI_PAGES)
    public Result<UiPageService.Detail> detail(@PathVariable String slug, HttpServletRequest request) {
        return Result.success(pages.detail(slug));
    }

    /** 按提交的版本保存草稿，用户端仍展示已发布的页面内容。 */
    @PutMapping("/{slug}")
    @Audited(AuditAction.PAGE_SAVE)
    @RequiresFeature(UI_PAGES)
    public Result<UiPageService.Detail> save(@PathVariable String slug, @RequestBody PageInput input, HttpServletRequest request) {
        UiPageService.Detail result = pages.save(slug, input.getVersion(), input.getDocument());
        PlatformOperationLog.result(request, result.getSlug(), result.getVersion(), result.getPublishedVersion());
        return Result.success(result);
    }

    /** 校验指定版本和引用资源后发布草稿，供用户端读取。 */
    @PostMapping("/{slug}/publish")
    @Audited(AuditAction.PAGE_PUBLISH)
    @RequiresFeature(UI_PUBLISH)
    public Result<UiPageService.Detail> publish(@PathVariable String slug, @RequestBody PageInput input, HttpServletRequest request) {
        UiPageService.Detail result = pages.publish(slug, input.getVersion());
        PlatformOperationLog.result(request, result.getSlug(), result.getVersion(), result.getPublishedVersion());
        return Result.success(result);
    }

    /** 下线指定版本的页面，保留草稿以供后续编辑。 */
    @PostMapping("/{slug}/unpublish")
    @Audited(AuditAction.PAGE_UNPUBLISH)
    @RequiresFeature(UI_PUBLISH)
    public Result<UiPageService.Detail> unpublish(@PathVariable String slug, @RequestBody PageInput input, HttpServletRequest request) {
        UiPageService.Detail result = pages.unpublish(slug, input.getVersion());
        PlatformOperationLog.result(request, result.getSlug(), result.getVersion(), result.getPublishedVersion());
        return Result.success(result);
    }

    /** 按页面标识和版本删除页面。仍被其他发布页面的启用模块链接时会拒绝删除。 */
    @DeleteMapping("/{slug}")
    @Audited(AuditAction.PAGE_DELETE)
    @RequiresFeature(UI_PUBLISH)
    public Result<Void> delete(@PathVariable String slug, @RequestParam Long version, HttpServletRequest request) {
        pages.delete(slug, version);
        PlatformOperationLog.result(request, slug, version, null);
        return Result.success();
    }

    /** 按页面标识读取已发布内容及可用图片地址，草稿不可通过此接口获取。 */
    @GetMapping("/{slug}/content")
    public Result<UiPageService.Published> content(@PathVariable String slug) {
        return Result.success(pages.content(slug));
    }

    @Data public static class PageInput {
        private String slug;
        private Long version;
        private UiPageDocument document;
    }
}
