import { Marked } from 'marked'

/**
 * 公告正文（Markdown）转为 <rich-text> 可用的 HTML：正文中的原始 HTML 按文字显示、不显示图片（与 Web 端 utils/markdown.js 一致，
 * 不借图片地址向外发送请求）；rich-text 本身不执行脚本、不支持事件。小程序中页面样式对 rich-text 内部不生效，标签样式写成内联，
 * 颜色与 uni.scss 一致
 */
const escape = (s) => String(s || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')

const md = new Marked({
  gfm: true,
  breaks: true,
  renderer: {
    html: ({ text }) => escape(text),
    image: ({ text }) => escape(text),
    // rich-text 不支持 input
    checkbox: ({ checked }) => `${checked ? '☑' : '☐'} `
  }
})

const STYLES = {
  h1: 'font-size:20px;font-weight:600;line-height:1.4;margin:24px 0 10px;',
  h2: 'font-size:18px;font-weight:600;line-height:1.4;margin:24px 0 10px;',
  h3: 'font-size:16px;font-weight:600;line-height:1.5;margin:18px 0 8px;',
  h4: 'font-size:15px;font-weight:600;line-height:1.5;margin:16px 0 6px;',
  h5: 'font-size:15px;font-weight:600;line-height:1.5;margin:16px 0 6px;',
  h6: 'font-size:15px;font-weight:600;line-height:1.5;margin:16px 0 6px;',
  p: 'margin:0 0 12px;',
  ul: 'padding-left:22px;margin:0 0 12px;',
  ol: 'padding-left:22px;margin:0 0 12px;',
  li: 'margin:4px 0;',
  blockquote: 'margin:0 0 12px;padding:10px 14px 1px;border-left:3px solid #1677ff;border-radius:4px;background:#f3f5f9;color:#566173;',
  table: 'border-collapse:collapse;min-width:100%;font-size:14px;line-height:1.5;',
  th: 'border:1px solid #dde3ec;padding:8px 10px;background:#f3f5f9;font-weight:600;text-align:left;white-space:nowrap;',
  td: 'border:1px solid #dde3ec;padding:8px 10px;white-space:nowrap;',
  code: 'padding:2px 5px;background:#f3f5f9;border-radius:4px;font-size:13px;word-break:break-all;',
  pre: 'margin:0 0 12px;padding:12px;background:#f3f5f9;border-radius:8px;font-size:13px;line-height:1.6;white-space:pre-wrap;word-break:break-all;',
  hr: 'margin:20px 0;border:none;border-top:1px solid #dde3ec;',
  a: 'color:#1677ff;word-break:break-all;'
}
const TAG_RE = new RegExp(`<(${Object.keys(STYLES).join('|')})(\\s[^>]*)?>`, 'g')

/** 表格的 align 属性转为样式 */
function styled(match, tag, attrs = '') {
  const align = attrs.match(/\salign="(\w+)"/)?.[1]
  return `<${tag}${attrs} style="${STYLES[tag]}${align ? `text-align:${align};` : ''}">`
}

export function renderNotice(text) {
  if (!text) return ''
  return md
    .parse(text, { async: false })
    .replace(TAG_RE, styled)
    .replace(/(<pre[^>]*>)<code[^>]*>/g, '$1<code>') // 代码块内不重复底色
    .replace(/<table/g, '<div style="overflow-x:auto;margin:0 0 12px;"><table') // 列多的表格横向滚动
    .replace(/<\/table>/g, '</table></div>')
}
