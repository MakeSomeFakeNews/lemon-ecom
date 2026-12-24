/** 修改密码页的说明与规则（password.xxx），表单名称在 common.password */
export default {
  resetTitle: '请设置自己的密码',
  resetTip: '当前密码由管理员设置，修改后继续使用',
  expiredTitle: '密码已过期',
  expiredTip: '为了账号安全，请修改密码后继续使用',
  rulesTitle: '新密码要求',
  rule: {
    length: '{min}–{max} 位',
    letter: '包含字母',
    upper: '包含大写字母',
    lower: '包含小写字母',
    digit: '包含数字',
    symbol: '包含符号',
    different: '与原密码不同'
  },
  notMet: '新密码需要：{rule}'
}
