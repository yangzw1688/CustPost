package com.kaiyun.modules.ui.service;

import com.kaiyun.infrastructure.storage.ObsStorageService;
import com.kaiyun.modules.cases.service.ServiceRecordValidator;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.modules.ui.dto.UiSaveDTO;
import com.kaiyun.modules.ui.entity.Ui;
import com.kaiyun.modules.ui.mapper.UiMapper;
import com.kaiyun.modules.ui.vo.UiVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** 界面内容管理；替换图片时同时协调数据库更新和 OBS 对象清理。 */
@Service
public class UiService {
    private static final Logger log = LoggerFactory.getLogger(UiService.class);
    private final UiMapper mapper;
    private final ObsStorageService storage;
    private final UiPublishedPages publishedPages;
    private final String defaultBannerObjectKey;

    public UiService(UiMapper mapper, ObsStorageService storage, UiPublishedPages publishedPages,
            @Value("${app.ui.default-banner-object-key:}") String defaultBannerObjectKey) {
        this.mapper = mapper;
        this.storage = storage;
        this.publishedPages = publishedPages;
        this.defaultBannerObjectKey = defaultBannerObjectKey.trim();
    }

    /** 按素材位置读取配置。用户端仅读取启用项，管理端可包含停用项。 */
    @Transactional(readOnly = true)
    public List<UiVO> list(String slot, boolean management) {
        UiValidator.slot(slot);
        return mapper.selectList(new LambdaQueryWrapper<Ui>().eq(Ui::getSlot, slot)
                .eq(!management, Ui::getEnabled, true).orderByAsc(Ui::getSortOrder, Ui::getId)
                .last("LIMIT 100")).stream().map(this::view).collect(Collectors.toList());
    }

    /** 读取页面引用的可用图片，并为 OBS 对象生成签名地址。 */
    public List<UiVO> pageImages(Set<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyList();
        return mapper.selectList(pageImageCriteria(ids)).stream().map(this::view).collect(Collectors.toList());
    }

    /** 验证指定编号集合中的素材都已启用且具有对象标识。 */
    public boolean hasAllPageImages(Set<Long> ids) {
        return ids.isEmpty() || mapper.selectCount(pageImageCriteria(ids)) == ids.size();
    }

    /** 复用发布校验和页面读取需要的可用图片筛选。 */
    private LambdaQueryWrapper<Ui> pageImageCriteria(Set<Long> ids) {
        return new LambdaQueryWrapper<Ui>().in(Ui::getId, ids).eq(Ui::getEnabled, true)
                .isNotNull(Ui::getObjectKey).ne(Ui::getObjectKey, "");
    }

    /** 新建或更新素材配置，可上传新文件。保留素材标识和发布引用约束。 */
    @Transactional(rollbackFor = Exception.class)
    public Long save(UiSaveDTO input, MultipartFile file) throws IOException {
        UiValidator.validate(input);
        String extension = file == null ? null : ServiceRecordValidator.validateImages(new MultipartFile[] {file}).get(0);
        if (file != null) storage.validateConfiguration();
        if (input.getId() != null && !input.getEnabled()) publishedPages.requireUnreferencedImage(input.getId());
        Ui record = input.getId() == null ? new Ui() : require(input.getId());
        if (input.getId() != null && !record.getAssetKey().equals(input.getAssetKey())) {
            throw new BusinessException(400, "已有配置的标识不可修改");
        }
        String oldKey = record.getObjectKey();
        BeanUtils.copyProperties(input, record);
        record.setUpdateTime(LocalDateTime.now());
        if (file != null) {
            String key = "ui/" + UUID.randomUUID().toString().replace("-", "") + extension;
            compensate(key, oldKey);
            storage.upload(key, file);
            record.setObjectKey(key);
        }
        if (input.getId() == null) {
            record.setCreateTime(record.getUpdateTime());
            if (mapper.insert(record) != 1 || record.getId() == null) throw new IllegalStateException("界面配置保存失败");
        } else if (mapper.updateById(record) != 1) throw new IllegalStateException("界面配置更新失败");
        return record.getId();
    }

    /** 校验已发布页面未引用素材后删除记录，并在提交后清理对应对象。 */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        publishedPages.requireUnreferencedImage(id);
        Ui record = require(id);
        if (hasKey(record.getObjectKey())) compensate(null, record.getObjectKey());
        if (mapper.deleteById(id) != 1) throw new IllegalStateException("界面配置删除失败");
    }

    /** 校验素材编号并读取锁定记录，避免并发修改或删除。 */
    private Ui require(Long id) {
        if (id == null || id <= 0) throw new BusinessException(400, "图片编号不正确");
        Ui record = mapper.selectForUpdate(id);
        if (record == null) throw new BusinessException(404, "界面配置不存在");
        return record;
    }
    /** 将素材映射为前端数据并生成链接，默认首页轮播可回退到配置的图片对象。 */
    private UiVO view(Ui record) {
        UiVO result = new UiVO();
        BeanUtils.copyProperties(record, result);
        String objectKey = record.getObjectKey();
        if (!hasKey(objectKey) && hasKey(defaultBannerObjectKey)
                && "home_banner".equals(record.getSlot()) && "home-health".equals(record.getAssetKey())
                && storage.isConfigured()) {
            objectKey = defaultBannerObjectKey;
        }
        result.setImageUrl(hasKey(objectKey) ? storage.signedUrl(objectKey) : "");
        return result;
    }
    private boolean hasKey(String key) { return key != null && !key.isEmpty(); }
    /** 注册素材事务回调，提交时清理旧对象，回滚时清理新对象。 */
    private void compensate(String newKey, String oldKey) {
        // 提交成功才删除旧图，回滚则删除新图；未知状态保留两者供核对。
        if (!TransactionSynchronizationManager.isSynchronizationActive()) throw new IllegalStateException("界面图片写入必须在事务中执行");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /** 事务结果未知时保留对象，并记录对象标识供核对。 */
            @Override public void afterCompletion(int status) {
                String key = status == STATUS_COMMITTED ? oldKey : status == STATUS_ROLLED_BACK ? newKey : null;
                if (status == STATUS_UNKNOWN) log.error("界面配置提交结果未知，请核对 OBS 对象，newKey={}, oldKey={}", newKey, oldKey);
                if (hasKey(key)) {
                    try { storage.delete(key); }
                    catch (Exception e) { log.error("界面图片清理失败，objectKey={}", key, e); }
                }
            }
        });
    }
}
