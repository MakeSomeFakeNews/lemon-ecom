package com.lemon.erp.modules.ecom.owh.connector;

import com.lemon.erp.modules.ecom.owh.model.OwhProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 第三方海外仓接口（SPI）：每个对接的服务商实现一个并注册为 Bean，由 {@link OwhRegistry} 按 {@link OwhProvider} 查找。
 * 与平台连接器（ChannelConnector）、物流商面单接口（CarrierConnector）相互独立。
 * <p>
 * SKU 统一使用本地物料编码（在海外仓后台登记商品时使用相同的 SKU）。调用方保证不在数据库事务中调用；
 * 接口错误统一抛出 {@code ecom.error.owh.*} 业务异常
 */
public interface OwhConnector {

    OwhProvider provider();

    /** 授权字段、正式 / 测试环境地址、能力 */
    OwhInfo info();

    /** 测试授权：默认拉取仓库列表 */
    default void test(OwhContext ctx) {
        warehouses(ctx);
    }

    /** 服务商的仓库列表 */
    List<OwhData.Warehouse> warehouses(OwhContext ctx);

    /** 物流产品（尾程渠道）列表；warehouseCode 为空时返回全部 */
    List<OwhData.Product> products(OwhContext ctx, String warehouseCode);

    /** 仓库的库存（全部 SKU，内部分页取完） */
    List<OwhData.Stock> inventory(OwhContext ctx, String warehouseCode);

    /** 创建入库单（ASN），返回服务商入库单号 */
    String createInbound(OwhContext ctx, OwhData.InboundDraft draft);

    /**
     * 按参考号查找服务商已有的有效入库单（不含已取消的）：推送超时、结果未知后重推前调用，避免重复创建。
     * 没有时为 null；服务商没有查询接口时也为 null。查询被拒绝、返回的内容无法判断时抛错，不能当成没有
     */
    default String findInbound(OwhContext ctx, String refNo) {
        return null;
    }

    /**
     * 按参考号查找服务商已有的有效出库单 / 调拨出库单。返回 null 会释放包裹、允许改用其他渠道发货，因此只有服务商明确没有
     * （查询成功且完整，不存在或只有已作废的）时才能返回 null；业务拒绝、系统繁忙、返回内容无法判断、超出可查询的范围一律抛错
     *
     * @param since 首次推送的时间，只需要查找之后创建的
     */
    default String findOutbound(OwhContext ctx, String refNo, LocalDateTime since) {
        return null;
    }

    /** 按参考号查找服务商已有的有效退件单，规则同 {@link #findInbound} */
    default String findReturn(OwhContext ctx, String refNo) {
        return null;
    }

    /** 查询入库单状态与各 SKU 的收货数量 */
    OwhData.InboundState queryInbound(OwhContext ctx, String owhOrderNo);

    /** 创建出库单（一件代发），返回服务商出库单号（部分服务商同时返回运单号） */
    OwhData.OutboundResult createOutbound(OwhContext ctx, OwhData.OutboundDraft draft);

    /** 查询出库单状态、运单号 */
    OwhData.OutboundState queryOutbound(OwhContext ctx, String owhOrderNo);

    /**
     * 取消出库单；服务商已开始作业时提交截单申请
     *
     * @return true 已取消；false 已提交截单，需要之后同步结果
     */
    boolean cancelOutbound(OwhContext ctx, String owhOrderNo, String reason);

    /** 费用明细（按费用日期，含首尾两天） */
    List<OwhData.Fee> fees(OwhContext ctx, LocalDate begin, LocalDate end);

    /** 创建退件单，返回服务商退件单号 */
    String createReturn(OwhContext ctx, OwhData.ReturnDraft draft);

    /** 查询退件单状态与各 SKU 的良品 / 不良品数量 */
    OwhData.ReturnState queryReturn(OwhContext ctx, String owhOrderNo);

    /**
     * 调拨出库（发往另一个海外仓或本地仓，收件人为调入仓的地址）。默认按出库单创建，服务商有专门的 B2B / 调拨出库接口时覆盖
     */
    default OwhData.OutboundResult createTransferOut(OwhContext ctx, OwhData.OutboundDraft draft) {
        return createOutbound(ctx, draft);
    }

    /** 仅需服务商单号时也必须经过同样的身份与状态核对。 */
    default String findTransferOut(OwhContext ctx, String refNo, LocalDateTime since, String warehouseCode) {
        OwhData.TransferOrder order = lookupTransferOut(ctx, refNo, since, warehouseCode);
        return order == null ? null : order.orderNo();
    }

    /** 按参考号查找唯一有效调拨单，同时核实详情。只有完整查空或逐单确认已作废才返回 null。 */
    default OwhData.TransferOrder lookupTransferOut(OwhContext ctx, String refNo, LocalDateTime since, String warehouseCode) {
        throw new com.lemon.erp.common.exception.BizException("ecom.error.owh.findIncomplete", provider(), refNo);
    }

    /** 以服务商单号、调拨参考号和原仓码交叉核实。无法确认任意一项都不能绑定或撤单。 */
    default boolean matchesTransferOut(OwhContext ctx, String orderNo, String refNo, String warehouseCode) {
        return false;
    }

    /** 身份和状态必须来自同一次查询的同一条明细，不能先验证一条再读取另一条的状态。 */
    default OwhData.OutboundState queryTransferOut(OwhContext ctx, String orderNo, String refNo, String warehouseCode) {
        return queryTransferOut(ctx, orderNo, refNo, warehouseCode, false);
    }

    /** 撤单或出库待核对时，未知状态不能按普通处理中兜底。 */
    default OwhData.OutboundState queryTransferOut(OwhContext ctx, String orderNo, String refNo, String warehouseCode, boolean requireKnownStatus) {
        throw new com.lemon.erp.common.exception.BizException("ecom.error.owh.transferOriginMismatch", refNo);
    }

    /** 需要通过再次查询判定撤单结果的服务商也必须核实返回的身份。 */
    default boolean cancelTransferOut(OwhContext ctx, String orderNo, String refNo, String warehouseCode) {
        return cancelOutbound(ctx, orderNo, null);
    }

    /**
     * 取消已推送的入库单（服务商还没有收货时）。服务商没有取消接口时抛出 {@code ecom.error.owh.cancelUnsupported}，
     * 页面提示到服务商后台作废后「标记已作废」；能力 {@link com.lemon.erp.modules.ecom.owh.model.OwhCapability#CANCEL_INBOUND}
     */
    default void cancelInbound(OwhContext ctx, String owhOrderNo) {
        throw new com.lemon.erp.common.exception.BizException("ecom.error.owh.cancelUnsupported", info().provider().name());
    }

    /** 取消已推送的退件单（服务商还没有收货时）；没有接口时同 {@link #cancelInbound} */
    default void cancelReturn(OwhContext ctx, String owhOrderNo) {
        throw new com.lemon.erp.common.exception.BizException("ecom.error.owh.cancelUnsupported", info().provider().name());
    }
}
