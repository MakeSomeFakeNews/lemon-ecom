import { t } from '@/locales'
import { ApprovalAction, ApproveMode, FlowStatus, NodeType } from '@web/constants/enums'
import { shortTime } from '@/utils/format'

/** 审批动作 → 时间线圆点颜色 */
const TONES = {
  [ApprovalAction.START]: 'primary',
  [ApprovalAction.APPROVE]: 'success',
  [ApprovalAction.REJECT]: 'danger',
  [ApprovalAction.TRANSFER]: 'primary',
  [ApprovalAction.TERMINATE]: 'danger',
  [ApprovalAction.PENDING]: 'warning'
}
/** 转交的意见由后端拼成「转交给「姓名」：说明」存库，拆开后按界面语言显示 */
const TRANSFER_NOTE = /^转交给「(.+?)」(?:：([\s\S]*))?$/ // i18n-ignore 与后端存库的格式一致

const join = (names) => names.filter(Boolean).join(t('approval.step.sep'))

/** 「谁 做了什么：意见」 */
function sentence(r) {
  const user = r.userName || '-'
  let text = t('approval.step.' + r.action.toLowerCase(), { user })
  let note = r.comment || ''
  const m = r.action === ApprovalAction.TRANSFER && note.match(TRANSFER_NOTE)
  if (m) {
    text = t('approval.step.transferTo', { user, to: m[1] })
    note = m[2] || ''
  }
  return note ? text + t('approval.step.colon') + note : text
}

function findNode(node, id) {
  for (let n = node; n; n = n.next) {
    if (n.id === id) return n
    for (const b of n.branches || []) {
      const hit = findNode(b.next, id)
      if (hit) return hit
    }
  }
  return null
}

/** 等待处理的节点：同一节点的多个审批人（会签、或签）合并为一项，本人排在最前 */
export function waitingNodes(detail, selfId) {
  const groups = new Map()
  for (const r of detail.records || []) {
    if (r.action !== ApprovalAction.PENDING) continue
    if (!groups.has(r.nodeId)) groups.set(r.nodeId, { nodeId: r.nodeId, nodeName: r.nodeName, people: [] })
    groups.get(r.nodeId).people.push(r)
  }
  return [...groups.values()].map((g) => {
    const mine = g.people.some((p) => p.userId === selfId)
    const names = g.people.filter((p) => p.userId !== selfId).map((p) => p.userName)
    if (mine) names.unshift(t('approval.step.you'))
    let text = mine && names.length === 1 ? t('approval.step.waitingYou') : names.some(Boolean) ? t('approval.step.waiting', { user: join(names) }) : t('approval.record.pending')
    const mode = findNode(detail.flow, g.nodeId)?.approveMode
    if (g.people.length > 1 && mode === ApproveMode.AND) text += t('approval.step.allOf')
    else if (g.people.length > 1 && mode === ApproveMode.OR) text += t('approval.step.anyOf')
    return { title: g.nodeName, text }
  })
}

/** 还没有走到的节点；条件分支要到达时才能确定走哪条，只提示到这里为止 */
function upcomingNodes(detail) {
  const status = detail.nodeStatus || {}
  const steps = []
  let stopped = false
  function walk(node) {
    for (let n = node; n && !stopped; n = n.next) {
      if (n.type === NodeType.CONDITION || n.type === NodeType.PARALLEL) {
        const visited = n.branches.filter((b) => status[b.id])
        if (n.type === NodeType.CONDITION && !visited.length) {
          steps.push({ title: n.name, time: '', desc: t('approval.step.byCondition') })
          stopped = true
          return
        }
        ;(n.type === NodeType.PARALLEL ? n.branches : visited).forEach((b) => walk(b.next))
      } else if (n.type !== NodeType.START && !status[n.id]) {
        const names = join(n.assignee?.names || [])
        steps.push({ title: n.name, time: '', desc: names && n.type === NodeType.CC ? t('approval.step.cc', { user: names }) : names })
      }
    }
  }
  walk(detail.flow)
  return steps
}

/** 审批记录 → l-steps：已发生的（按时间）、等待中的、还没到的 */
export function approvalSteps(detail, selfId) {
  const done = (detail.records || [])
    .filter((r) => r.action !== ApprovalAction.PENDING)
    .map((r) => ({
      title: r.action === ApprovalAction.START || !r.nodeName ? t('approval.record.' + r.action.toLowerCase()) : r.nodeName,
      time: shortTime(r.time),
      desc: sentence(r),
      tone: TONES[r.action]
    }))
  if (detail.status !== FlowStatus.RUNNING) return done
  const waiting = waitingNodes(detail, selfId).map((w) => ({ title: w.title, time: t('approval.step.now'), desc: w.text, tone: TONES[ApprovalAction.PENDING] }))
  return [...done, ...waiting, ...upcomingNodes(detail)]
}

/** 流程被拒绝、撤回、终止时的说明（谁、为什么） */
export function closingNote(detail) {
  const closing = [ApprovalAction.REJECT, ApprovalAction.CANCEL, ApprovalAction.TERMINATE]
  const last = (detail.records || []).filter((r) => closing.includes(r.action)).pop()
  return last ? sentence(last) : ''
}
