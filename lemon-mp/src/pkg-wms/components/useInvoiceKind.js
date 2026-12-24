import { computed, ref } from 'vue'
import { t } from '@/locales'
import { bizRule } from '@/store/bizRules'
import { useDict } from '@/store/dict'

/**
 * 发票类型（业务字典 scm_invoice_kind，扩展值为税率）与新明细的税率，与 Web 端一致：
 * 选择后明细税率（赠品行除外）统一调整为该税率，之后可逐行修改；不选时新明细为业务参数的默认税率
 *
 * @param rows 明细行 ref
 */
export function useInvoiceKind(rows) {
  const dict = useDict('scm_invoice_kind')
  const invoiceKind = ref(null)
  const kindRate = (d) => (d && d.extValue != null && d.extValue !== '' ? Number(d.extValue) : null)
  const currentRate = () => kindRate(dict.scm_invoice_kind.find((d) => d.value === invoiceKind.value))

  const invoiceKindChoices = computed(() => [
    { value: null, label: t('wms.sale.invoiceKindNone') },
    ...dict.scm_invoice_kind.map((d) => ({ value: d.value, label: kindRate(d) != null ? t('trade.form.kindRate', { name: d.label, rate: kindRate(d) }) : d.label }))
  ])
  const invoiceKindIndex = computed(() => Math.max(0, invoiceKindChoices.value.findIndex((k) => k.value === invoiceKind.value)))

  /** 业务参数：默认税率（%）；读取失败时为空，由后端按默认税率处理（issue #82） */
  const defaultTaxRate = computed(() => {
    const v = bizRule('scm.defaultTaxRate', null)
    return v == null || v === '' ? null : Number(v)
  })
  /** 新明细的税率：发票类型的税率，没有时为默认税率 */
  const newRowTaxRate = () => currentRate() ?? defaultTaxRate.value

  function changeInvoiceKind(index) {
    invoiceKind.value = invoiceKindChoices.value[index]?.value ?? null
    const rate = currentRate()
    if (rate == null) return
    const goods = rows.value.filter((r) => !r.gift)
    goods.forEach((r) => (r.taxRate = rate))
    if (goods.length) uni.showToast({ title: t('wms.sale.invoiceKindApplied', { n: goods.length, rate }), icon: 'none' })
  }

  return { invoiceKind, invoiceKindChoices, invoiceKindIndex, newRowTaxRate, changeInvoiceKind }
}
