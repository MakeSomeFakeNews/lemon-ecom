import axios from 'axios'
import { currentLocale, t } from '@/locales'

/**
 * 物流商免登录报价：不使用登录状态（不带 Authorization，也不跳转登录页），令牌放在请求头 X-Quote-Token。
 * 失败时抛出带提示文字的 Error，由页面显示
 */
async function call(method, token, data) {
  let res
  try {
    res = await axios.request({
      url: '/api/ecom/public/freight-quote',
      method,
      data,
      timeout: 15000,
      headers: { 'X-Quote-Token': token, 'Accept-Language': currentLocale() }
    })
  } catch (e) {
    throw new Error(e.response?.data?.msg || t('layout.networkError'))
  }
  if (res.data?.code !== 200) throw new Error(res.data?.msg || t('layout.requestFailed'))
  return res.data.data
}

/** 询价内容与自己已提交的报价 */
export const openFreightQuote = (token) => call('get', token)
/** 提交 / 修改报价（整体替换） */
export const submitFreightQuote = (token, quotes) => call('put', token, { quotes })
