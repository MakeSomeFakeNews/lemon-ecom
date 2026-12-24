package com.lemon.erp.modules.ecom.aplus.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lemon.erp.common.exception.BizException;
import com.lemon.erp.common.i18n.Messages;
import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.framework.file.FileStorageService;
import com.lemon.erp.framework.message.MessageCategory;
import com.lemon.erp.framework.message.MessageSender;
import com.lemon.erp.framework.security.SecurityUtils;
import com.lemon.erp.modules.ecom.aplus.connector.AmazonAplusClient;
import com.lemon.erp.modules.ecom.aplus.dto.AplusRequests;
import com.lemon.erp.modules.ecom.aplus.dto.AplusViews;
import com.lemon.erp.modules.ecom.aplus.entity.EcomAplusContent;
import com.lemon.erp.modules.ecom.aplus.entity.EcomAplusImage;
import com.lemon.erp.modules.ecom.aplus.mapper.EcomAplusContentMapper;
import com.lemon.erp.modules.ecom.aplus.mapper.EcomAplusImageMapper;
import com.lemon.erp.modules.ecom.aplus.model.AplusStatus;
import com.lemon.erp.modules.ecom.connector.ConnectorContext;
import com.lemon.erp.modules.ecom.connector.HttpJson;
import com.lemon.erp.modules.ecom.entity.EcomStore;
import com.lemon.erp.modules.ecom.fba.service.FbaSupport;
import com.lemon.erp.modules.ecom.oper.scope.EcomStoreScope;
import com.lemon.erp.modules.ecom.service.EcomSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A+ 页面：从亚马逊同步列表与内容、在本地编辑、上传图片、校验、保存到亚马逊、关联 ASIN、提交审核。
 * <p>
 * 编辑先保存在本地（dirty = 1），保存到亚马逊时整份内容提交；内容按 contentDocument 原样存取，不支持编辑的模块不会丢失。
 * 同步时本地有未保存的修改不覆盖，只更新状态。亚马逊接口在事务之外调用，每一步成功后立即记录，中途失败可以重试
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AplusService {

    private static final String IMAGE_DIR = "aplus";
    private static final long IMAGE_MAX_SIZE = 2L * 1024 * 1024;
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png");
    /** 每次同步最多取内容的页面数，其余的打开时再取 */
    private static final int FETCH_LIMIT = 100;
    private static final int ERROR_MAX = 1000;

    private final EcomAplusContentMapper contentMapper;
    private final EcomAplusImageMapper imageMapper;
    private final AmazonAplusClient client;
    private final FbaSupport support;
    private final EcomSyncService syncService;
    private final FileStorageService fileStorageService;
    private final MessageSender messageSender;

    // ---------------------------------------------------------------- 查询

    public PageResult<EcomAplusContent> page(long current, long size, Long storeId, AplusStatus status, String keyword) {
        Page<EcomAplusContent> page = Page.of(current, size);
        contentMapper.selectPageList(page, storeId, status, StringUtils.hasText(keyword) ? keyword.trim() : null);
        return PageResult.of(page);
    }

    private EcomAplusContent get(Long id) {
        return EcomStoreScope.require(() -> contentMapper.selectById(id), "ecom.error.aplus.notFound");
    }

    /** 详情：同步时没有取内容的，打开时取 */
    public EcomAplusContent detail(Long id) {
        EcomAplusContent c = get(id);
        if (c.getDocumentJson() == null && c.getContentKey() != null) {
            fetchContent(context(c.getStoreId()), id, c.getContentKey());
            c = get(id);
        }
        c.setDocument(c.getDocumentJson() == null ? null : HttpJson.MAPPER.readTree(c.getDocumentJson()));
        c.setAsinList(split(c.getAsins()));
        c.setImages(c.getDocument() == null ? List.of() : images(c.getStoreId(), AplusDocuments.imageIds(c.getDocument())));
        return c;
    }

    private List<AplusViews.Image> images(Long storeId, Collection<String> ids) {
        return ids.isEmpty() ? List.of() : imageMapper.selectList(Wrappers.<EcomAplusImage>lambdaQuery().eq(EcomAplusImage::getStoreId, storeId)
                .in(EcomAplusImage::getUploadId, ids)).stream().map(AplusService::view).toList();
    }

    private static AplusViews.Image view(EcomAplusImage i) {
        return new AplusViews.Image(i.getUploadId(), i.getUrl(), i.getName(), i.getWidth(), i.getHeight());
    }

    private ConnectorContext context(Long storeId) {
        return syncService.requireContext(support.amazonStore(storeId));
    }

    private static List<String> split(String asins) {
        return StringUtils.hasText(asins) ? List.of(asins.split(",")) : List.of();
    }

    // ---------------------------------------------------------------- 本地编辑

    public Long create(AplusRequests.Save req) {
        if (req.storeId() == null) {
            throw new BizException("ecom.error.storeNotFound");
        }
        EcomStore store = support.amazonStore(req.storeId());
        EcomAplusContent c = new EcomAplusContent();
        c.setStoreId(store.getId());
        c.setStatus(AplusStatus.LOCAL);
        c.setCreateBy(SecurityUtils.getUserIdOrNull());
        fill(c, req);
        contentMapper.insert(c);
        return c.getId();
    }

    /** 修改本地内容，保存到亚马逊之前亚马逊上的页面不变 */
    public void update(Long id, AplusRequests.Save req) {
        EcomAplusContent old = get(id);
        if (old.getStatus() == AplusStatus.SUBMITTED) {
            throw new BizException("ecom.error.aplus.inReview", old.getName());
        }
        EcomAplusContent c = new EcomAplusContent();
        fill(c, req);
        contentMapper.update(Wrappers.<EcomAplusContent>lambdaUpdate().set(EcomAplusContent::getName, c.getName()).set(EcomAplusContent::getLocale, c.getLocale())
                .set(EcomAplusContent::getContentType, c.getContentType()).set(EcomAplusContent::getDocumentJson, c.getDocumentJson())
                .set(EcomAplusContent::getAsins, c.getAsins()).set(EcomAplusContent::getAsinCount, c.getAsinCount())
                .set(EcomAplusContent::getRemark, c.getRemark()).set(EcomAplusContent::getDirty, 1).set(EcomAplusContent::getErrorMsg, null)
                .eq(EcomAplusContent::getId, id));
    }

    private static void fill(EcomAplusContent c, AplusRequests.Save req) {
        ObjectNode doc = AplusDocuments.prepare(req.document(), req.name().trim(), req.locale());
        List<String> asins = req.asins() == null ? List.of() : req.asins().stream().distinct().toList();
        c.setName(req.name().trim());
        c.setLocale(req.locale());
        c.setContentType(HttpJson.text(doc, "contentType"));
        c.setDocumentJson(HttpJson.MAPPER.writeValueAsString(doc));
        c.setAsins(asins.isEmpty() ? null : String.join(",", asins));
        c.setAsinCount(asins.size());
        c.setRemark(StringUtils.hasText(req.remark()) ? req.remark().trim() : null);
        c.setDirty(1);
    }

    /** 亚马逊没有删除页面的接口：只能删除还没有保存到亚马逊的，或亚马逊上已不存在的 */
    public void delete(Long id) {
        EcomAplusContent c = get(id);
        if (c.getStatus() != AplusStatus.LOCAL && c.getStatus() != AplusStatus.REMOVED) {
            throw new BizException("ecom.error.aplus.cannotDelete", c.getName());
        }
        contentMapper.deleteById(id);
    }

    // ---------------------------------------------------------------- 图片

    /** 上传图片到亚马逊，本地留一份用于预览 */
    public AplusViews.Image uploadImage(Long storeId, MultipartFile file) {
        ConnectorContext ctx = context(storeId);
        if (file == null || file.isEmpty() || !IMAGE_TYPES.contains(String.valueOf(file.getContentType()))) {
            throw new BizException("ecom.error.aplus.imageType");
        }
        if (file.getSize() > IMAGE_MAX_SIZE) {
            throw new BizException("ecom.error.aplus.imageTooLarge", IMAGE_MAX_SIZE / 1024 / 1024);
        }
        byte[] content;
        BufferedImage image;
        try {
            content = file.getBytes();
            image = ImageIO.read(new ByteArrayInputStream(content));
        } catch (IOException e) {
            throw new BizException("ecom.error.aplus.imageType");
        }
        if (image == null) {
            throw new BizException("ecom.error.aplus.imageType");
        }
        String name = StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : "image";
        String uploadId = client.upload(ctx, content, file.getContentType(), name);
        EcomAplusImage i = new EcomAplusImage();
        i.setStoreId(storeId);
        i.setUploadId(uploadId);
        i.setUrl(fileStorageService.storeImage(file, IMAGE_DIR, IMAGE_MAX_SIZE));
        i.setName(name.length() <= 128 ? name : name.substring(name.length() - 128));
        i.setWidth(image.getWidth());
        i.setHeight(image.getHeight());
        imageMapper.insert(i);
        return view(i);
    }

    // ---------------------------------------------------------------- 校验、保存到亚马逊、提交审核

    /** 用亚马逊的接口校验本地内容，返回错误与提醒 */
    public List<AplusViews.Issue> validate(Long id) {
        EcomAplusContent c = requireDocument(id);
        List<AplusViews.Issue> issues = client.validate(context(c.getStoreId()), c.getDocument(), c.getAsinList());
        setError(id, errorsOf(issues));
        return issues;
    }

    private static String errorsOf(List<AplusViews.Issue> issues) {
        String errors = issues.stream().filter(AplusViews.Issue::error).map(i -> i.code() + ": " + i.message()).collect(Collectors.joining("; "));
        return errors.isEmpty() ? null : errors;
    }

    private EcomAplusContent requireDocument(Long id) {
        EcomAplusContent c = detail(id);
        if (c.getDocument() == null) {
            throw new BizException("ecom.error.aplus.documentInvalid");
        }
        AplusDocuments.checkComplete(c.getDocument());
        return c;
    }

    /** 保存到亚马逊（草稿）并替换关联的 ASIN */
    public void push(Long id) {
        push(requireDocument(id));
    }

    private String push(EcomAplusContent c) {
        if (c.getStatus() == AplusStatus.SUBMITTED) {
            throw new BizException("ecom.error.aplus.inReview", c.getName());
        }
        ConnectorContext ctx = context(c.getStoreId());
        try {
            String oldKey = c.getStatus() == AplusStatus.REMOVED ? null : c.getContentKey();
            String key = client.save(ctx, oldKey, c.getDocument());
            // 立即记录标识，之后的步骤失败时重试不会再新建一份
            contentMapper.update(Wrappers.<EcomAplusContent>lambdaUpdate().set(EcomAplusContent::getContentKey, key)
                    .set(EcomAplusContent::getStatus, AplusStatus.DRAFT).eq(EcomAplusContent::getId, c.getId()));
            if (oldKey != null || !c.getAsinList().isEmpty()) {
                client.relate(ctx, key, c.getAsinList());
            }
            // 期间又有修改时保持未保存的标记
            EcomAplusContent now = contentMapper.selectById(c.getId());
            boolean same = Objects.equals(now.getDocumentJson(), c.getDocumentJson()) && Objects.equals(now.getAsins(), c.getAsins());
            contentMapper.update(Wrappers.<EcomAplusContent>lambdaUpdate().set(same, EcomAplusContent::getDirty, 0).set(EcomAplusContent::getErrorMsg, null)
                    .set(EcomAplusContent::getSyncTime, LocalDateTime.now()).eq(EcomAplusContent::getId, c.getId()));
            return key;
        } catch (RuntimeException e) {
            setError(c.getId(), e.getMessage());
            throw e;
        }
    }

    /** 提交审核：先校验（有错误时不提交），本地有修改的先保存到亚马逊 */
    public void submit(Long id) {
        EcomAplusContent c = requireDocument(id);
        if (c.getStatus() == AplusStatus.SUBMITTED) {
            throw new BizException("ecom.error.aplus.inReview", c.getName());
        }
        if (c.getAsinList().isEmpty()) {
            throw new BizException("ecom.error.aplus.asinRequired");
        }
        ConnectorContext ctx = context(c.getStoreId());
        String errors = errorsOf(client.validate(ctx, c.getDocument(), c.getAsinList()));
        if (errors != null) {
            setError(id, errors);
            throw new BizException("ecom.error.aplus.validateFailed", errors);
        }
        boolean needPush = Integer.valueOf(1).equals(c.getDirty()) || c.getContentKey() == null || c.getStatus() == AplusStatus.REMOVED;
        String key = needPush ? push(c) : c.getContentKey();
        try {
            client.submit(ctx, key);
        } catch (RuntimeException e) {
            setError(id, e.getMessage());
            throw e;
        }
        contentMapper.update(Wrappers.<EcomAplusContent>lambdaUpdate().set(EcomAplusContent::getStatus, AplusStatus.SUBMITTED)
                .set(EcomAplusContent::getSubmitTime, LocalDateTime.now()).set(EcomAplusContent::getErrorMsg, null).eq(EcomAplusContent::getId, id));
    }

    /** 撤下：从全部关联的 ASIN 上停用页面 */
    public void suspend(Long id) {
        EcomAplusContent c = get(id);
        if (c.getStatus() != AplusStatus.APPROVED) {
            throw new BizException("ecom.error.aplus.notApproved", c.getName());
        }
        client.suspend(context(c.getStoreId()), c.getContentKey());
        contentMapper.update(Wrappers.<EcomAplusContent>lambdaUpdate().set(EcomAplusContent::getStatus, AplusStatus.DRAFT).eq(EcomAplusContent::getId, id));
    }

    private void setError(Long id, String message) {
        contentMapper.update(Wrappers.<EcomAplusContent>lambdaUpdate()
                .set(EcomAplusContent::getErrorMsg, message == null || message.length() <= ERROR_MAX ? message : message.substring(0, ERROR_MAX))
                .eq(EcomAplusContent::getId, id));
    }

    // ---------------------------------------------------------------- 同步

    /** 从亚马逊同步一个店铺的页面：新增、有更新的取内容与关联 ASIN，本地有修改的只更新状态，亚马逊上没有的标为已不存在 */
    public AplusViews.SyncOutcome sync(Long storeId) {
        ConnectorContext ctx = context(storeId);
        List<AmazonAplusClient.Meta> metas = client.search(ctx);
        Map<String, EcomAplusContent> local = new HashMap<>();
        contentMapper.selectRemote(storeId).forEach(c -> local.put(c.getContentKey(), c));
        int created = 0;
        int updated = 0;
        List<Runnable> fetches = new ArrayList<>();
        for (AmazonAplusClient.Meta m : metas) {
            EcomAplusContent c = local.remove(m.key());
            AplusStatus status = status(m.status());
            if (c == null) {
                EcomAplusContent n = new EcomAplusContent();
                n.setStoreId(storeId);
                n.setContentKey(m.key());
                n.setName(m.name() == null ? "-" : m.name());
                n.setStatus(status);
                n.setDirty(0);
                n.setAsinCount(0);
                n.setAmzUpdateTime(m.updateTime());
                n.setSyncTime(LocalDateTime.now());
                contentMapper.insert(n);
                fetches.add(() -> fetchContent(ctx, n.getId(), m.key()));
                created++;
                continue;
            }
            boolean dirty = Integer.valueOf(1).equals(c.getDirty());
            boolean changed = !Objects.equals(seconds(m.updateTime()), seconds(c.getAmzUpdateTime()));
            boolean conflict = dirty && changed && c.getAmzUpdateTime() != null;
            contentMapper.update(Wrappers.<EcomAplusContent>lambdaUpdate().set(EcomAplusContent::getStatus, status)
                    .set(!dirty && m.name() != null, EcomAplusContent::getName, m.name()).set(EcomAplusContent::getAmzUpdateTime, m.updateTime())
                    // 内容已过期：清空后重新取，超出本次数量的打开时再取
                    .set(changed && !dirty, EcomAplusContent::getDocumentJson, null)
                    .set(conflict, EcomAplusContent::getErrorMsg, Messages.get(Messages.DEFAULT_LOCALE, "ecom.text.aplus.remoteChanged"))
                    .set(EcomAplusContent::getSyncTime, LocalDateTime.now()).eq(EcomAplusContent::getId, c.getId()));
            if (changed && !dirty) {
                fetches.add(() -> fetchContent(ctx, c.getId(), m.key()));
            }
            if (changed || c.getStatus() != status) {
                updated++;
            }
            notifyReviewed(c, status);
        }
        for (EcomAplusContent gone : local.values()) {
            contentMapper.update(Wrappers.<EcomAplusContent>lambdaUpdate().set(EcomAplusContent::getStatus, AplusStatus.REMOVED)
                    .set(EcomAplusContent::getSyncTime, LocalDateTime.now()).eq(EcomAplusContent::getId, gone.getId()));
        }
        fetches.stream().limit(FETCH_LIMIT).forEach(Runnable::run);
        return new AplusViews.SyncOutcome(metas.size(), created, updated, local.size());
    }

    /** 取内容与关联的 ASIN；失败时记录原因，打开时重新取，不影响其他页面 */
    private void fetchContent(ConnectorContext ctx, Long id, String key) {
        try {
            JsonNode doc = client.document(ctx, key);
            if (!doc.isObject()) {
                throw new BizException("ecom.error.aplus.documentInvalid");
            }
            List<String> asins = client.asins(ctx, key);
            contentMapper.update(Wrappers.<EcomAplusContent>lambdaUpdate().set(EcomAplusContent::getDocumentJson, HttpJson.MAPPER.writeValueAsString(doc))
                    .set(EcomAplusContent::getLocale, HttpJson.text(doc, "locale")).set(EcomAplusContent::getContentType, HttpJson.text(doc, "contentType"))
                    .set(EcomAplusContent::getAsins, asins.isEmpty() ? null : String.join(",", asins)).set(EcomAplusContent::getAsinCount, asins.size())
                    .set(EcomAplusContent::getErrorMsg, null).eq(EcomAplusContent::getId, id));
        } catch (BizException e) {
            log.warn("Fetching A+ content {} failed: {}", id, e.getMessage());
            setError(id, e.getMessage());
        }
    }

    /** 定时任务：有审核中页面的店铺更新状态，返回 店铺数、失败说明 */
    public String syncSubmitted() {
        List<Long> storeIds = contentMapper.selectSubmittedStoreIds();
        List<String> failures = new ArrayList<>();
        for (Long storeId : storeIds) {
            try {
                sync(storeId);
            } catch (BizException e) {
                failures.add(support.store(storeId).getName() + ": " + e.getMessage());
            }
        }
        return "同步 " + storeIds.size() + " 个店铺" + (failures.isEmpty() ? "" : "，失败：" + String.join("; ", failures)); // i18n-ignore 任务日志存库
    }

    /** 审核有结果时通知创建人（同步进来的页面没有创建人，通知可以编辑的用户） */
    private void notifyReviewed(EcomAplusContent c, AplusStatus status) {
        if (c.getStatus() != AplusStatus.SUBMITTED || status != AplusStatus.APPROVED && status != AplusStatus.REJECTED) {
            return;
        }
        String title = (status == AplusStatus.APPROVED ? "A+ 页面审核通过：" : "A+ 页面审核未通过：") + c.getName(); // i18n-ignore 站内消息存库
        String body = status == AplusStatus.APPROVED ? "已发布到关联的 ASIN" : "亚马逊接口不返回原因，请到卖家后台查看后修改重新提交"; // i18n-ignore 站内消息存库
        MessageSender.Message message = MessageSender.Message.of(MessageCategory.REMIND, title, body, "/ecom/aplus?id=" + c.getId());
        if (c.getCreateBy() != null) {
            messageSender.send(List.of(c.getCreateBy()), message);
        } else {
            messageSender.sendToPermission("ecom:aplus:submit", message);
        }
    }

    private static LocalDateTime seconds(LocalDateTime t) {
        return t == null ? null : t.withNano(0);
    }

    static AplusStatus status(String s) {
        return switch (String.valueOf(s)) {
            case "APPROVED" -> AplusStatus.APPROVED;
            case "SUBMITTED" -> AplusStatus.SUBMITTED;
            case "REJECTED" -> AplusStatus.REJECTED;
            default -> AplusStatus.DRAFT;
        };
    }
}
