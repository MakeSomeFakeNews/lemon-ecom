/** Hints and rules on the change-password page (password.xxx); field names are in common.password */
export default {
  resetTitle: 'Set your own password',
  resetTip: 'Your current password was set by an administrator. Change it to continue',
  expiredTitle: 'Your password has expired',
  expiredTip: 'To keep your account safe, change your password to continue',
  rulesTitle: 'New password must have',
  rule: {
    length: '{min}–{max} characters',
    letter: 'A letter',
    upper: 'An uppercase letter',
    lower: 'A lowercase letter',
    digit: 'A number',
    symbol: 'A symbol',
    different: 'Different from the current one'
  },
  notMet: 'New password requirement: {rule}'
}
