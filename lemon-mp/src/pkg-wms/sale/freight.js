import { reactive, watch } from 'vue'
import { t } from '@/locales'
import { cashAccounts } from '@/api/wms'
import { FreightBearer, FreightSettle } from '@web/constants/enums'

/**
 * 快速开单的运费：状态由页面持有（录入界面 SaleFreight 在弹层中，关闭即销毁）。
 * check()（返回错误提示，没有为空串）、payload()（请求中的运费字段，没有运费时为空对象）、reset()。
 * 本公司承担现付生成费用支出单（类别「销售运费」，来源为该出库单），月结生成承运商应付；代垫运费另生成客户应收（应收 = 货款 + 代垫运费）
 */
export function useFreight() {
  const freight = reactive({ amount: 0, bearer: FreightBearer.COMPANY, settle: FreightSettle.CASH, accountId: null, carrier: null, accounts: [] })

  // 有运费时加载付款账户（现金 / 银行末级科目），只有一个时默认选中
  watch(
    () => freight.amount,
    async (v) => {
      if (!(v > 0) || freight.accounts.length) return
      freight.accounts = (await cashAccounts().catch(() => [])) || []
      if (!freight.accountId && freight.accounts.length === 1) freight.accountId = freight.accounts[0].id
    }
  )

  function check() {
    if (!(freight.amount > 0)) return ''
    if (freight.settle === FreightSettle.CASH && !freight.accountId) return t('wms.sale.freightSelectAccount')
    if (freight.settle === FreightSettle.MONTHLY && !freight.carrier) return t('wms.sale.freightSelectCarrier')
    return ''
  }

  function payload() {
    if (!(freight.amount > 0)) return {}
    return {
      freight: freight.amount,
      freightBearer: freight.bearer,
      freightSettle: freight.settle,
      freightAccountId: freight.settle === FreightSettle.CASH ? freight.accountId : null,
      carrierSupplierId: freight.carrier?.id || null
    }
  }

  /** 保存后清空运费（账户、付款方式保留，便于连续开单） */
  function reset() {
    freight.amount = 0
    freight.carrier = null
  }

  return { freight, check, payload, reset }
}
