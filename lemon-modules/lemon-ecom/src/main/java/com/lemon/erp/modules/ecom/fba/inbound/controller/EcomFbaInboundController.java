package com.lemon.erp.modules.ecom.fba.inbound.controller;

import com.lemon.erp.common.result.PageResult;
import com.lemon.erp.common.result.R;
import com.lemon.erp.framework.log.OperLog;
import com.lemon.erp.framework.log.OperType;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaInboundRequests;
import com.lemon.erp.modules.ecom.fba.inbound.dto.FbaPlanDetail;
import com.lemon.erp.modules.ecom.fba.inbound.entity.EcomFbaPlan;
import com.lemon.erp.modules.ecom.fba.inbound.model.FbaPlanStatus;
import com.lemon.erp.modules.ecom.fba.inbound.service.FbaInboundFinishService;
import com.lemon.erp.modules.ecom.fba.inbound.service.FbaInboundFlowService;
import com.lemon.erp.modules.ecom.fba.inbound.service.FbaInboundPlanService;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * FBA 入库计划 /ecom/fba/inbound-plan：提交到亚马逊的操作都是异步的，接口返回最新详情（running 为 true 时由页面调用 refresh 查询结果）
 */
@RestController
@RequestMapping("/ecom/fba/inbound-plan")
@RequiredArgsConstructor
public class EcomFbaInboundController {

    private final FbaInboundPlanService planService;
    private final FbaInboundFlowService flowService;
    private final FbaInboundFinishService finishService;

    @GetMapping
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:list')")
    public R<PageResult<EcomFbaPlan>> page(@RequestParam(defaultValue = "1") long current, @RequestParam(defaultValue = "10") long size,
                                           @RequestParam(required = false) Long storeId, @RequestParam(required = false) FbaPlanStatus status,
                                           @RequestParam(required = false) String keyword) {
        return R.ok(planService.page(current, size, storeId, status, keyword));
    }

    /** 各状态的计划数（状态标签页）：{ 状态: 数量 }，条件与列表相同、不含状态 */
    @GetMapping("/status-counts")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:list')")
    public R<Map<String, Long>> statusCounts(@RequestParam(required = false) Long storeId, @RequestParam(required = false) String keyword) {
        return R.ok(planService.statusCounts(storeId, keyword));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:list')")
    public R<FbaPlanDetail> get(@PathVariable Long id) {
        return R.ok(planService.detail(id));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:add')")
    @OperLog(title = "FBA 入库计划", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> create(@Validated @RequestBody FbaInboundRequests.PlanRequest req) {
        return R.ok(planService.create(req));
    }

    /** 由已确认的发货计划生成草稿 */
    @PostMapping("/from-shipment-plan/{shipmentPlanId}")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:add')")
    @OperLog(title = "FBA 入库计划", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> fromShipmentPlan(@PathVariable Long shipmentPlanId) {
        return R.ok(planService.fromShipmentPlan(shipmentPlanId));
    }

    /** 由头程货件草稿生成草稿 */
    @PostMapping("/from-inbound/{inboundId}")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:add')")
    @OperLog(title = "FBA 入库计划", type = OperType.INSERT) // i18n-ignore 操作日志标题存库
    public R<Long> fromInbound(@PathVariable Long inboundId) {
        return R.ok(planService.fromInbound(inboundId));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:edit')")
    @OperLog(title = "FBA 入库计划", type = OperType.UPDATE) // i18n-ignore 操作日志标题存库
    public R<Void> update(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.PlanRequest req) {
        planService.update(id, req);
        return R.ok();
    }

    @DeleteMapping("/{ids}")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:remove')")
    @OperLog(title = "FBA 入库计划", type = OperType.DELETE) // i18n-ignore 操作日志标题存库
    public R<Void> delete(@PathVariable List<Long> ids) {
        planService.delete(ids);
        return R.ok();
    }

    /** 查询进行中的操作的结果并返回最新详情（页面定时调用） */
    @PostMapping("/{id}/refresh")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:list')")
    public R<FbaPlanDetail> refresh(@PathVariable Long id) {
        flowService.refresh(id);
        return R.ok(planService.detail(id));
    }

    /** 查询备货要求并更新草稿的负责方 */
    @PostMapping("/{id}/prep/query")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:edit')")
    @OperLog(title = "FBA 入库计划", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> queryPrep(@PathVariable Long id) {
        flowService.queryPrep(id);
        return R.ok(planService.detail(id));
    }

    /** 设置商品的备货分类 */
    @PostMapping("/{id}/prep")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划设置备货分类", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> setPrep(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.PrepRequest req) {
        flowService.setPrep(id, req);
        return R.ok(planService.detail(id));
    }

    /** 提交草稿，创建亚马逊入库计划 */
    @PostMapping("/{id}/submit")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划提交", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> submit(@PathVariable Long id) {
        flowService.submitPlan(id);
        return R.ok(planService.detail(id));
    }

    /** 生成装箱方案 */
    @PostMapping("/{id}/packing/generate")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划生成装箱方案", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> generatePacking(@PathVariable Long id) {
        flowService.generatePacking(id);
        return R.ok(planService.detail(id));
    }

    /** 确认装箱方案 */
    @PostMapping("/{id}/packing/confirm")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划确认装箱方案", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> confirmPacking(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.ConfirmOption req) {
        flowService.confirmPacking(id, req);
        return R.ok(planService.detail(id));
    }

    /** 保存一个装箱组 / 货件的箱子（不提交） */
    @PutMapping("/{id}/boxes")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划装箱", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> saveBoxes(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.GroupBoxes req) {
        planService.saveBoxes(id, req);
        return R.ok(planService.detail(id));
    }

    /** 提交装箱信息到亚马逊 */
    @PostMapping("/{id}/packing/submit")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划提交装箱", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> submitPacking(@PathVariable Long id) {
        flowService.submitPacking(id);
        return R.ok(planService.detail(id));
    }

    /** 生成分仓方案 */
    @PostMapping("/{id}/placement/generate")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划生成分仓方案", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> generatePlacement(@PathVariable Long id) {
        flowService.generatePlacement(id);
        return R.ok(planService.detail(id));
    }

    /** 确认分仓（不可撤销，按方案收取入库配置费） */
    @PostMapping("/{id}/placement/confirm")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:confirm')")
    @OperLog(title = "FBA 入库计划确认分仓", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> confirmPlacement(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.ConfirmOption req) {
        flowService.confirmPlacement(id, req);
        return R.ok(planService.detail(id));
    }

    /** 生成运输方案 */
    @PostMapping("/{id}/transport/generate")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划生成运输方案", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> generateTransport(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.TransportGenerate req) {
        flowService.generateTransport(id, req.readyDate());
        return R.ok(planService.detail(id));
    }

    /** 查询送仓时间窗 */
    @PostMapping("/{id}/window/generate")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划查询送仓时间窗", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> generateWindows(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.WindowGenerate req) {
        flowService.generateWindows(id, req.shipmentIds());
        return R.ok(planService.detail(id));
    }

    /** 确认送仓时间窗 */
    @PostMapping("/{id}/window/confirm")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划确认送仓时间窗", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> confirmWindows(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.WindowConfirm req) {
        flowService.confirmWindows(id, req.selections());
        return R.ok(planService.detail(id));
    }

    /** 确认运输（不可更改，合作承运商按报价收费） */
    @PostMapping("/{id}/transport/confirm")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:confirm')")
    @OperLog(title = "FBA 入库计划确认运输", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> confirmTransport(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.TransportConfirm req) {
        flowService.confirmTransport(id, req);
        return R.ok(planService.detail(id));
    }

    /** 回传运单号 */
    @PostMapping("/{id}/tracking")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:track')")
    @OperLog(title = "FBA 入库计划回传运单号", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> updateTracking(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.Tracking req) {
        flowService.updateTracking(id, req);
        return R.ok(planService.detail(id));
    }

    /** 同步货件状态与接收数量 */
    @PostMapping("/{id}/receipts")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:track')")
    @OperLog(title = "FBA 入库计划同步接收数量", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> syncReceipts(@PathVariable Long id) {
        flowService.syncReceipts(id);
        return R.ok(planService.detail(id));
    }

    /** 与亚马逊核对，按实际状态推进计划 */
    @PostMapping("/{id}/reconcile")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:submit')")
    @OperLog(title = "FBA 入库计划核对", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> reconcile(@PathVariable Long id) {
        flowService.reconcile(id);
        return R.ok(planService.detail(id));
    }

    /** 生成 / 关联头程货件 */
    @PostMapping("/{id}/inbounds")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:generate')")
    @OperLog(title = "FBA 入库计划生成头程货件", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> generateInbounds(@PathVariable Long id, @Validated @RequestBody FbaInboundRequests.GenerateInbounds req) {
        finishService.generate(id, req);
        return R.ok(planService.detail(id));
    }

    /** 取消计划 */
    @PostMapping("/{id}/cancel")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:cancel')")
    @OperLog(title = "FBA 入库计划取消", type = OperType.OTHER) // i18n-ignore 操作日志标题存库
    public R<FbaPlanDetail> cancel(@PathVariable Long id) {
        flowService.cancel(id);
        return R.ok(planService.detail(id));
    }

    /** 箱标 PDF 的下载地址（v0 getLabels 的 PageType；箱数很多时按页取，pageStart 从 0 开始） */
    @GetMapping("/{id}/labels")
    @PreAuthorize("@ss.hasPerm('ecom:fbaInbound:track')")
    public R<String> labels(@PathVariable Long id, @RequestParam String shipmentId,
                            @RequestParam @Pattern(regexp = "PackageLabel_[A-Za-z0-9_]{1,40}", message = "{ecom.valid.fbaIn.pageTypeInvalid}") String pageType,
                            @RequestParam(defaultValue = "0") int pageStart) {
        return R.ok(flowService.labels(id, shipmentId, pageType, Math.max(0, pageStart)));
    }
}
