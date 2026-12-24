package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.modules.ecom.entity.EcomOrder;
import com.lemon.erp.modules.ecom.entity.EcomOrderItem;

import java.util.List;

/**
 * 一张订单在一个包裹中发出的部分
 *
 * @param order 订单，运单号、承运商、发货时间为该包裹的，{@code getShipPackageRef()} 为包裹号
 * @param items 该包裹中属于这张订单的行，数量为该包裹发出的件数
 */
public record ChannelShipment(EcomOrder order, List<EcomOrderItem> items) {
}
