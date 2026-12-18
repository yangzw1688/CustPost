package com.kaiyun.modules.ui.controller;

import com.kaiyun.common.web.Result;
import com.kaiyun.infrastructure.logging.AuditAction;
import com.kaiyun.infrastructure.logging.Audited;
import com.kaiyun.infrastructure.logging.PlatformOperationLog;
import com.kaiyun.modules.auth.service.RequiresFeature;
import com.kaiyun.modules.ui.dto.UiSaveDTO;
import com.kaiyun.modules.ui.service.UiService;
import com.kaiyun.modules.ui.vo.UiVO;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import javax.servlet.http.HttpServletRequest;

import static com.kaiyun.modules.auth.service.AdminFeature.UI_ASSETS;
import static com.kaiyun.modules.auth.service.AdminFeature.UI_PAGES;

@RestController
@RequestMapping("/api/ui")
public class UiController {
    private final UiService service;
    public UiController(UiService service) { this.service = service; }

    /** 按素材位置返回已启用的图片配置，供用户端读取。 */
    @GetMapping
    public Result<List<UiVO>> list(@RequestParam(defaultValue = "home_banner") String slot) {
        return Result.success(service.list(slot, false));
    }
    /** 按位置返回素材管理列表，包含已停用的记录。 */
    @GetMapping("/manage")
    @RequiresFeature(UI_ASSETS)
    public Result<List<UiVO>> manage(@RequestParam(defaultValue = "home_banner") String slot) {
        return Result.success(service.list(slot, true));
    }
    /** 按位置读取编辑页面可选择的启用素材。 */
    @GetMapping("/page-assets")
    @RequiresFeature(UI_PAGES)
    public Result<List<UiVO>> pageAssets(@RequestParam(defaultValue = "page_image") String slot) {
        return Result.success(service.list(slot, false));
    }
    /** 保存素材配置，可随表单上传新图片，返回素材编号。 */
    @PostMapping("/save")
    @Audited(AuditAction.ASSET_SAVE)
    @RequiresFeature(UI_ASSETS)
    public Result<Long> save(@ModelAttribute UiSaveDTO input,
            @RequestParam(value = "file", required = false) MultipartFile file, HttpServletRequest request) throws IOException {
        Long id = service.save(input, file);
        PlatformOperationLog.result(request, "ui/" + id, null, null);
        return Result.success(id);
    }
    /** 删除指定素材。已被发布页面的图片模块引用时需先解除引用。 */
    @DeleteMapping("/{id}")
    @Audited(AuditAction.ASSET_DELETE)
    @RequiresFeature(UI_ASSETS)
    public Result<Void> delete(@PathVariable Long id, HttpServletRequest request) {
        service.delete(id);
        PlatformOperationLog.result(request, "ui/" + id, null, null);
        return Result.success();
    }
}
