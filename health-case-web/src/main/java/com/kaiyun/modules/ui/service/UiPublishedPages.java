package com.kaiyun.modules.ui.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kaiyun.common.exception.BusinessException;
import com.kaiyun.modules.ui.dto.UiPageDocument;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
final class UiPublishedPages {
    private static final Pattern PAGE_PATH = Pattern.compile("/pages/([a-z][a-z0-9-]{0,47})/?", Pattern.CASE_INSENSITIVE);
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    UiPublishedPages(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** 在事务内按标识顺序锁定页面记录，并返回已发布内容，串行化发布、下线和素材停用。 */
    Map<String, UiPageDocument> lockPublishedPages() {
        return jdbc.query("SELECT slug, published_json FROM ui_page ORDER BY slug FOR UPDATE", rows -> {
            Map<String, UiPageDocument> pages = new LinkedHashMap<>();
            while (rows.next()) {
                String published = rows.getString("published_json");
                if (published != null) {
                    pages.put(rows.getString("slug"), UiPageDocumentCodec.read(json, published, "已发布页面配置读取失败"));
                }
            }
            return pages;
        });
    }

    /** 发布前校验启用模块中的站内页面链接目标。允许链接到页面自身。 */
    void requirePublishedTargets(Map<String, UiPageDocument> pages, String slug, UiPageDocument document) {
        for (String target : pageTargets(document)) {
            if (!slug.equals(target) && !pages.containsKey(target)) {
                throw new BusinessException(400, "链接目标 /pages/" + target + " 尚未发布或不存在，请先发布目标页面或修改链接");
            }
        }
    }

    /** 检查其他已发布页面的启用模块有无指向该页面的链接。 */
    void requireUnreferencedPage(String slug) {
        for (Map.Entry<String, UiPageDocument> page : lockPublishedPages().entrySet()) {
            if (!slug.equals(page.getKey()) && pageTargets(page.getValue()).contains(slug)) {
                throw referenced(page.getKey(), "页面链接");
            }
        }
    }

    /** 检查已发布页面的启用图片模块是否仍引用指定素材。 */
    void requireUnreferencedImage(Long imageId) {
        for (Map.Entry<String, UiPageDocument> page : lockPublishedPages().entrySet()) {
            if (imageIds(page.getValue()).contains(imageId)) throw referenced(page.getKey(), "图片素材");
        }
    }

    /** 收集文档中启用图片模块实际引用的素材编号。 */
    static Set<Long> imageIds(UiPageDocument document) {
        return document.getBlocks().stream().filter(block -> Boolean.TRUE.equals(block.getEnabled()) && "image".equals(block.getType())
                && block.getImageId() != null).map(UiPageDocument.Block::getImageId).collect(Collectors.toSet());
    }

    /** 从启用入口、按钮和图片模块的链接中提取受管理页面标识。 */
    private Set<String> pageTargets(UiPageDocument document) {
        return document.getBlocks().stream().filter(block -> Boolean.TRUE.equals(block.getEnabled()))
                .flatMap(block -> {
                    if ("links".equals(block.getType())) {
                        return block.getItems().stream().filter(item -> Boolean.TRUE.equals(item.getEnabled())).map(UiPageDocument.Link::getLinkUrl);
                    }
                    if ("button".equals(block.getType()) || "image".equals(block.getType())) return Stream.of(block.getLinkUrl());
                    return Stream.empty();
                }).map(this::managedPageSlug).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    /** 从规范化后的站内页面路径解析可识别的页面标识。 */
    private String managedPageSlug(String url) {
        if (url == null || !url.startsWith("/") || url.startsWith("//")) return null;
        try {
            Matcher path = PAGE_PATH.matcher(URI.create(url).normalize().getPath());
            return path.matches() ? path.group(1) : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private BusinessException referenced(String slug, String label) {
        return new BusinessException(409, "已发布页面「" + slug + "」仍在使用该" + label + "，请先移除引用并重新发布");
    }
}
