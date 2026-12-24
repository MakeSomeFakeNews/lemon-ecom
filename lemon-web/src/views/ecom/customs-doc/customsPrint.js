import { useDictStore } from '@/store/dict'
import { t } from '@/locales'
import { findDict } from '@/utils/dict'
import { writeWorkbook } from '@/utils/excel'
import { price, qty } from '@/utils/number'
import { printDocs } from '@/utils/print'

/**
 * 报关单据的打印与导出：报关草单、商业发票、装箱单、申报要素表共用同一份快照。
 * 打印走打印模板（PDF），导出为一个 Excel、每种单据一个工作表；两者的表头、明细列相同
 */
const n = (key) => t(`print.name.${key}`)
const DICTS = ['ecom_trade_mode', 'ecom_deal_term', 'ecom_transport_mode', 'ecom_customs_brand_type', 'ecom_export_preference']
const num = (v, digits = 4) => (v == null ? '' : qty(v, digits))
const col = (key, field, extra = {}) => ({ title: n(key), key: field, ...extra })
const numCol = (key, field) => col(key, field, { align: 'right' })

async function labels() {
  const store = useDictStore()
  const dicts = Object.fromEntries(await Promise.all(DICTS.map(async (d) => [d, await store.load(d)])))
  return (type, value) => (value ? (findDict(dicts[type], value)?.label ?? value) : '')
}

/** 报关草单 */
function declaration(d, label) {
  return {
    type: 'ecom.customsDeclaration',
    title: n('exportDeclaration'),
    fields: [
      [n('shipper'), d.shipperName], [n('shipperCode'), d.shipperCode], [n('consignee'), d.consigneeName], [n('exportPort'), d.exportPort],
      [n('declareDate'), d.declareDate], [n('declarationNo'), d.declarationNo], [n('transportMode'), label('ecom_transport_mode', d.transportMode)], [n('transportNo'), d.transportNo],
      [n('tradeMode'), label('ecom_trade_mode', d.tradeMode)], [n('dealTerm'), label('ecom_deal_term', d.dealTerm)], [n('destCountry'), d.destCountry], [n('contractNo'), d.contractNo],
      [n('packageType'), d.packageType], [n('boxCount'), d.boxCount], [n('grossWeight'), num(d.grossWeight, 3)], [n('netWeight'), num(d.netWeight, 3)], [n('broker'), d.broker],
      [n('inboundNos'), d.inbounds.map((i) => i.inboundNo).join(', ')]
    ],
    columns: [col('itemNo', 'lineNo'), col('hsCode', 'hsCode'), col('goodsNameCn', 'nameCn'), col('declareElements', 'declareElements'), numCol('quantity', 'qty'), col('unit', 'unit'),
      numCol('unitPrice', 'unitPrice'), numCol('lineTotal', 'amount'), col('currency', 'currency'), col('originCountry', 'originCountry'), col('destCountry', 'destCountry')],
    rows: d.items.map((i) => ({ ...i, qty: num(i.qty), unitPrice: price(i.unitPrice), amount: num(i.amount, 2), currency: d.currency, destCountry: d.destCountry })),
    totals: { lineNo: n('total'), amount: num(d.totalAmount, 2) },
    signs: [n('prepared'), n('approved')],
    note: d.remark
  }
}

/** 商业发票 */
function invoice(d, label) {
  return {
    type: 'ecom.commercialInvoice',
    title: n('commercialInvoice'),
    fields: [
      [n('shipper'), d.shipperName], [n('consignee'), d.consigneeName], [n('consigneeAddress'), d.consigneeAddress, true], [n('contractNo'), d.contractNo],
      [n('date'), d.declareDate || String(d.createTime || '').slice(0, 10)], [n('dealTerm'), label('ecom_deal_term', d.dealTerm)], [n('destCountry'), d.destCountry],
      [n('transportMode'), label('ecom_transport_mode', d.transportMode)]
    ],
    columns: [col('itemNo', 'lineNo'), col('goodsNameEn', 'nameEn'), col('goodsNameCn', 'nameCn'), col('hsCode', 'hsCode'), col('destHsCode', 'destHsCode'), col('originCountry', 'originCountry'),
      numCol('quantity', 'qty'), col('unit', 'unit'), numCol('unitPrice', 'unitPrice'), numCol('lineTotal', 'amount'), col('currency', 'currency')],
    rows: d.items.map((i) => ({ ...i, qty: num(i.qty), unitPrice: price(i.unitPrice), amount: num(i.amount, 2), currency: d.currency })),
    totals: { lineNo: n('total'), amount: num(d.totalAmount, 2) },
    signs: [n('prepared'), n('approved')]
  }
}

const sizeText = (b) => ([b.length, b.width, b.height].every((v) => v != null) ? `${Number(b.length)} × ${Number(b.width)} × ${Number(b.height)}` : '')

/** 装箱单：全部货件都有装箱明细时逐箱列出，否则按商品行列出 */
function packing(d) {
  const packed = new Set((d.boxes || []).map((b) => b.inboundNo))
  const byBox = d.inbounds.every((i) => packed.has(i.inboundNo))
  const multi = d.inbounds.length > 1
  let last
  const rows = byBox
    ? d.boxes.map((b) => {
        // 同一箱有多个商品时，箱号、毛重、尺寸只在第一行显示
        const key = `${b.inboundNo}-${b.boxNo}`
        const first = key !== last
        last = key
        return { boxNo: first ? (multi ? key : b.boxNo) : '', nameEn: b.nameEn, nameCn: b.nameCn, qty: num(b.qty), unit: b.unit, boxCount: first ? 1 : '', netWeight: num(b.netWeight, 3),
          grossWeight: first ? num(b.grossWeight, 3) : '', size: first ? sizeText(b) : '' }
      })
    : d.items.map((i) => ({ boxNo: '', nameEn: i.nameEn, nameCn: i.nameCn, qty: num(i.qty), unit: i.unit, boxCount: i.boxCount ?? '', netWeight: num(i.netWeight, 3),
        grossWeight: num(i.grossWeight, 3), size: '' }))
  return {
    type: 'ecom.exportPackingList',
    title: n('exportPackingList'),
    fields: [
      [n('shipper'), d.shipperName], [n('consignee'), d.consigneeName], [n('consigneeAddress'), d.consigneeAddress, true], [n('contractNo'), d.contractNo],
      [n('date'), d.declareDate || String(d.createTime || '').slice(0, 10)], [n('destCountry'), d.destCountry], [n('boxCount'), d.boxCount],
      [n('grossWeight'), num(d.grossWeight, 3)], [n('netWeight'), num(d.netWeight, 3)], [n('volumeTotal'), num(d.volume)]
    ],
    columns: [col('boxNo', 'boxNo'), col('goodsNameEn', 'nameEn'), col('goodsNameCn', 'nameCn'), numCol('quantity', 'qty'), col('unit', 'unit'), numCol('boxCount', 'boxCount'),
      numCol('netWeight', 'netWeight'), numCol('grossWeight', 'grossWeight'), col('boxSize', 'size')],
    rows,
    totals: { boxNo: n('total'), boxCount: d.boxCount ?? '', netWeight: num(d.netWeight, 3), grossWeight: num(d.grossWeight, 3) },
    signs: [n('packer'), n('prepared')]
  }
}

/** 申报要素表 */
function elements(d, label) {
  return {
    type: 'ecom.declareElements',
    title: n('declareElementsSheet'),
    fields: [[n('shipper'), d.shipperName], [n('destCountry'), d.destCountry], [n('contractNo'), d.contractNo]],
    columns: [col('itemNo', 'lineNo'), col('hsCode', 'hsCode'), col('goodsNameCn', 'nameCn'), col('goodsNameEn', 'nameEn'), col('brandType', 'brandType'),
      col('exportPreference', 'exportPreference'), col('texture', 'texture'), col('purpose', 'purpose'), col('declareElements', 'declareElements'), col('originCountry', 'originCountry')],
    rows: d.items.map((i) => ({ ...i, brandType: label('ecom_customs_brand_type', i.brandType), exportPreference: label('ecom_export_preference', i.exportPreference) })),
    signs: [n('prepared')]
  }
}

const BUILDERS = { declaration, invoice, packing, elements }
export const PRINT_KINDS = Object.keys(BUILDERS)

/** 打印一种单据（PDF 预览） */
export async function printCustoms(d, kind) {
  const doc = BUILDERS[kind](d, await labels())
  return printDocs({ ...doc, no: d.docNo }, doc.title, doc.type)
}

/** 导出全部单据：一个 Excel，每种单据一个工作表 */
export async function exportCustoms(d) {
  const label = await labels()
  await writeWorkbook(d.docNo, PRINT_KINDS.map((kind) => {
    const doc = BUILDERS[kind](d, label)
    const rows = doc.rows.map((r) => doc.columns.map((c) => r[c.key] ?? ''))
    if (doc.totals) rows.push(doc.columns.map((c) => doc.totals[c.key] ?? ''))
    return { name: doc.title, intro: [[doc.title], ...doc.fields.map(([k, v]) => [k, v ?? ''])], headers: doc.columns.map((c) => ({ title: c.title })), rows }
  }))
}
