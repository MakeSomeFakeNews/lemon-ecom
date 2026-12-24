import { readExcelHeaders } from '@/utils/excel'
import { printLabels } from '@/utils/labels'

const CODE = /^(?:(?:AZ|ZA):[A-Z0-9]{26}|(?:\(01\)|01)\d{14}(?:\(21\)|21)[A-Za-z0-9]{7,20})$/i
/** 一次导入的上限（与后端一致） */
export const MAX_CODES = 20000

/** 从文字中取出透明码：按空白、逗号、分号、引号拆开后逐个识别，表头、GTIN 等其他内容忽略 */
export const extractCodes = (text) =>
  String(text || '')
    .split(/[\s,;"']+/)
    .map((s) => s.trim())
    .filter((s) => CODE.test(s))

/** 读取透明码文件（csv / txt / xlsx） */
export async function readCodes(file) {
  if (/\.xlsx$/i.test(file.name)) {
    const { headers, samples } = await readExcelHeaders(file, MAX_CODES + 1)
    return extractCodes([...headers, ...samples.flat()].join('\n'))
  }
  return extractCodes(await file.text())
}

/** 打印一批透明码标签（每个码一张），labels 为分配 / 补打接口的返回 */
export const printTransparency = (labels) =>
  printLabels('label.transparency', labels.codes.map((code) => ({ code, sku: labels.sellerSku, title: labels.title, asin: labels.asin })))
