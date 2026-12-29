<template>
  <view>
    <template v-if="detail">
      <!-- 谁、申请什么、现在到哪一步 -->
      <view class="dt__hero">
        <view class="dt__person">
          <view class="dt__avatar">{{ initial(detail.startUserName) }}</view>
          <view class="dt__person-text">
            <view class="dt__person-name">{{ detail.startUserName || '-' }}</view>
            <view class="dt__person-time">{{ t('approval.submittedAt', { time: shortTime(detail.startTime) }) }}</view>
          </view>
          <l-tag :text="dictText(dict.wf_status, detail.status)" :color="dictColor(dict.wf_status, detail.status)" />
        </view>
        <view class="dt__title">{{ detail.processName || detail.name }}</view>
        <view v-if="figure" class="dt__figure">
          <view class="dt__figure-label">{{ figure.label }}</view>
          <view class="dt__figure-value">{{ figure.value }}</view>
        </view>
        <view class="dt__now" :class="'dt__now--' + now.tone">
          <l-icon :name="now.icon" :size="36" :color="now.color" />
          <view class="dt__now-main">
            <view v-for="(line, i) in now.lines" :key="i" class="dt__now-line">
              <view class="dt__now-title">{{ line.title }}</view>
              <view v-if="line.text" class="dt__now-text">{{ line.text }}</view>
            </view>
          </view>
        </view>
      </view>

      <!-- 业务单据发起的流程显示发起时的业务信息，字典值显示为标签；设计器表单按字段显示 -->
      <l-card v-if="rows.length || !figure" :title="isBusiness ? t('approval.business') : t('approval.form')">
        <view v-if="!rows.length" class="l-muted">{{ t('approval.noForm') }}</view>
        <view v-for="r in rows" :key="r.key" class="dt__row" :class="{ 'dt__row--block': r.block }">
          <text class="dt__row-label">{{ r.label }}</text>
          <view class="dt__row-value">
            <l-tag v-if="r.dictType" :text="dictText(dict[r.dictType], r.value)" :color="dictColor(dict[r.dictType], r.value)" />
            <text v-else :class="{ 'l-num': r.number }" :user-select="true">{{ r.value }}</text>
          </view>
        </view>
      </l-card>

      <l-card :title="t('approval.records')">
        <l-steps :items="steps" />
      </l-card>

      <template v-if="canHandle || detail.cancelable">
        <view class="l-footer-space" />
        <view class="l-footer">
          <template v-if="canHandle">
            <view v-if="detail.cancelable" class="dt__side" hover-class="dt__side--hover" @click="openAction('cancel')">
              <l-icon name="undo-2" :size="38" />
              <text class="dt__side-text">{{ t('approval.action.cancel') }}</text>
            </view>
            <view class="dt__side" hover-class="dt__side--hover" @click="openAction('transfer')">
              <l-icon name="arrow-left-right" :size="38" />
              <text class="dt__side-text">{{ t('approval.action.transfer') }}</text>
            </view>
            <button class="l-btn l-btn--danger" @click="openAction('reject')">{{ t('approval.action.reject') }}</button>
            <button class="l-btn dt__approve" @click="openAction('approve')">{{ t('approval.action.approve') }}</button>
          </template>
          <button v-else class="l-btn l-btn--default" @click="openAction('cancel')">{{ t('approval.action.cancelRequest') }}</button>
        </view>
      </template>
    </template>
    <l-empty v-else-if="failed" icon="circle-alert" :text="t('approval.loadFailed')">
      <button class="l-btn l-btn--ghost dt__retry" @click="load">{{ t('approval.retry') }}</button>
    </l-empty>
    <l-skeleton v-else :rows="3" />

    <!-- 同意 / 拒绝 / 转交 / 撤回：填写意见 -->
    <l-popup v-model:show="actionOpen" :title="action ? FORMS[action].title : ''">
      <template v-if="action">
        <l-field v-if="action === 'transfer'" :label="t('approval.action.transferTo')" required>
          <view class="dt__picker" @click="openPicker">
            <text v-if="transferee">{{ transferee.nickname || transferee.username }}</text>
            <text v-else class="l-placeholder">{{ t('approval.action.notSelected') }}</text>
            <l-icon name="chevron-right" :size="32" color="#b6bfcc" />
          </view>
        </l-field>
        <l-field :label="FORMS[action].label" :required="action === 'reject'">
          <textarea
            v-model="comment"
            class="l-textarea"
            fixed
            :maxlength="COMMENT_MAX"
            :cursor-spacing="120"
            :placeholder="FORMS[action].placeholder"
            placeholder-class="l-placeholder"
          />
          <view v-if="comment.length > COMMENT_MAX - 100" class="dt__count">{{ comment.length }}/{{ COMMENT_MAX }}</view>
        </l-field>
      </template>
      <template #footer>
        <button class="l-btn dt__submit" :class="{ 'l-btn--danger': action === 'reject' || action === 'cancel' }" @click="submit">
          {{ action ? FORMS[action].submit : '' }}
        </button>
      </template>
    </l-popup>

    <!-- 选择转交人 -->
    <l-popup v-model:show="pickerOpen" :title="t('approval.user.title')" height="80vh">
      <view class="dt__search">
        <l-icon name="search" :size="34" color="#8893a5" />
        <input
          v-model="userKeyword"
          class="dt__search-input"
          :placeholder="t('approval.user.searchPh')"
          placeholder-class="l-placeholder"
          confirm-type="search"
          @confirm="users.refresh()"
        />
        <view v-if="userKeyword" class="dt__search-clear" @click="clearUserKeyword"><l-icon name="circle-x" :size="34" color="#b6bfcc" /></view>
      </view>
      <scroll-view scroll-y class="dt__users" @scrolltolower="users.more()">
        <view
          v-for="u in users.list"
          :key="u.id"
          class="dt__user"
          :class="{ 'dt__user--disabled': u.id === userState.user?.id }"
          @click="pickUser(u)"
        >
          <view class="dt__avatar">{{ initial(u.nickname || u.username) }}</view>
          <view class="dt__user-main">
            <view class="dt__user-name">
              <text>{{ u.nickname || u.username }}</text>
              <text v-if="u.id === userState.user?.id" class="dt__user-self">{{ t('approval.user.self') }}</text>
            </view>
            <view class="dt__user-sub">{{ userSub(u) }}</view>
          </view>
          <l-icon v-if="transferee && transferee.id === u.id" name="check" :size="40" color="#1677ff" />
        </view>
        <l-empty :failed="users.failed" v-if="users.loaded && !users.list.length" icon="users" :text="t('approval.user.empty')" />
        <l-load-more v-else-if="users.list.length" :status="users.status" />
      </scroll-view>
    </l-popup>
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { FlowStatus, FormFieldType } from '@web/constants/enums'
import { approveTask, cancelInstance, getInstance, pageIdentityUsers, rejectTask, transferTask } from '@/api/workflow'
import { usePaged } from '@/composables/usePaged'
import { runAction } from '@/composables/useAction'
import { useTitle } from '@/composables/useTitle'
import { requestSubscribe } from '@/utils/subscribe'
import { dictColor, dictText, useDict } from '@/store/dict'
import { hasPerm, userState } from '@/store/user'
import { ensureLogin } from '@/utils/session'
import { money, shortTime } from '@/utils/format'
import { approvalSteps, closingNote, waitingNodes } from './steps'

/**
 * 流程实例详情：发起人与当前进度、业务信息或表单、审批记录；当前用户有待办时可同意 / 拒绝 / 转交，发起人在审批中可撤回
 */
const { t } = useI18n()
useTitle('approval.detailTitle')
const dict = useDict('wf_status')
const COMMENT_MAX = 500

const FORMS = computed(() => ({
  approve: {
    title: t('approval.action.approveTitle'),
    label: t('approval.action.comment'),
    placeholder: t('approval.action.commentPh'),
    submit: t('approval.action.approve'),
    done: t('approval.action.approved')
  },
  reject: {
    title: t('approval.action.rejectTitle'),
    label: t('approval.action.rejectReason'),
    placeholder: t('approval.action.rejectReasonPh'),
    submit: t('approval.action.reject'),
    done: t('approval.action.rejected')
  },
  transfer: {
    title: t('approval.action.transferTitle'),
    label: t('approval.action.transferNote'),
    placeholder: t('approval.action.commentPh'),
    submit: t('approval.action.transfer'),
    done: t('approval.action.transferred')
  },
  cancel: {
    title: t('approval.action.cancelRequest'),
    label: t('approval.action.cancelReason'),
    placeholder: t('approval.action.cancelPh'),
    submit: t('approval.action.cancel'),
    done: t('approval.action.cancelled')
  }
}))

const id = ref('')
const detail = ref(null)
const failed = ref(false)
const canHandle = computed(() => !!detail.value?.todoTaskId && hasPerm('wf:task:todo'))
const selfId = computed(() => userState.user?.id)
const initial = (name) => (name || '?').slice(0, 1).toUpperCase()

onLoad(async (q) => {
  id.value = decodeURIComponent(q.id || '')
  if (await ensureLogin()) load()
})

async function load() {
  failed.value = false
  try {
    const data = await getInstance(id.value)
    // 业务变量中的字典（请假类型、凭证来源等）
    const types = [...new Set((data.business || []).map((b) => b.dictType).filter(Boolean))]
    if (types.length) useDict(...types)
    detail.value = data
  } catch {
    // 错误已提示
    failed.value = true
  }
}

// 当前进度
const NOW = {
  [FlowStatus.RUNNING]: { tone: 'warning', icon: 'clock', color: '#b56200' },
  [FlowStatus.APPROVED]: { tone: 'success', icon: 'circle-check', color: '#0b7d4f' },
  [FlowStatus.REJECTED]: { tone: 'danger', icon: 'circle-x', color: '#c62f34' },
  [FlowStatus.CANCELED]: { tone: 'default', icon: 'undo-2', color: '#566173' }
}
const now = computed(() => {
  const d = detail.value
  const style = NOW[d.status] || NOW[FlowStatus.CANCELED]
  if (d.status === FlowStatus.RUNNING) {
    const lines = waitingNodes(d, selfId.value)
    return { ...style, lines: lines.length ? lines : [{ title: dictText(dict.wf_status, d.status) }] }
  }
  const title = t('approval.endedAt', { status: dictText(dict.wf_status, d.status), time: shortTime(d.endTime) })
  return { ...style, lines: [{ title, text: d.status === FlowStatus.APPROVED ? '' : closingNote(d) }] }
})
const steps = computed(() => approvalSteps(detail.value, selfId.value))

// 申请内容 / 业务信息
const isBusiness = computed(() => !!detail.value?.business?.length)
const display = (v) => (v === null || v === undefined || v === '' ? '-' : typeof v === 'object' ? JSON.stringify(v) : String(v))
const isZero = (v) => v === null || v === undefined || v === '' || Number(v) === 0
/** 金额类字段：表单由企业自行设计，按字段标识或名称判断 */
const MONEY_RE = /amount|budget|price|fee|cost|money|金额|费用|单价|总价/i // i18n-ignore 匹配表单字段名称
const isMoney = (f) => f.type === FormFieldType.NUMBER && (MONEY_RE.test(f.field) || MONEY_RE.test(f.label || ''))
/** 整单优惠类变量（wholeDiscount、wholeDiscountRate、wholeDiscountDelta 等）全部为 0 / 空时不显示（单据没有整单优惠） */
const isDiscountField = (b) => String(b.field).startsWith('wholeDiscount')

/** 业务变量或设计器表单字段；没有表单定义时直接显示变量 */
const fields = computed(() => {
  const d = detail.value
  if (!d) return []
  if (isBusiness.value) {
    const discounts = d.business.filter(isDiscountField)
    return discounts.length && discounts.every((b) => isZero(b.value)) ? d.business.filter((b) => !isDiscountField(b)) : d.business
  }
  if (d.form?.length) return d.form.map((f) => ({ field: f.field, label: f.label, type: f.type, value: d.formData?.[f.field] }))
  return Object.entries(d.formData || {}).map(([k, v]) => ({ field: k, label: k, value: v }))
})
/** 第一个金额字段在顶部突出显示 */
const figureField = computed(() => fields.value.find((f) => isMoney(f) && typeof f.value === 'number'))
const figure = computed(() => figureField.value && { label: figureField.value.label, value: money(figureField.value.value) })
const BLOCK_LENGTH = 20
const rows = computed(() =>
  fields.value
    .filter((f) => f !== figureField.value)
    .map((f) => {
      const number = f.type === FormFieldType.NUMBER && typeof f.value === 'number'
      const value = f.dictType ? f.value : !number ? display(f.value) : isMoney(f) ? money(f.value) : f.value.toLocaleString('en-US', { maximumFractionDigits: 2 })
      return { key: f.field, label: f.label, dictType: f.dictType, number, value, block: !f.dictType && value !== '-' && (f.type === FormFieldType.TEXTAREA || value.length > BLOCK_LENGTH) }
    })
)

// 操作
const action = ref('')
const actionOpen = computed({ get: () => !!action.value, set: (v) => !v && (action.value = '') })
const comment = ref('')
const transferee = ref(null)

function openAction(type) {
  action.value = type
  comment.value = ''
  transferee.value = null
}

async function submit() {
  // 审批人处理完一条待办，顺便续订下一次的审批提醒（只能在点击事件中同步申请）
  requestSubscribe()
  const type = action.value
  const text = comment.value.trim() || undefined
  if (type === 'transfer' && !transferee.value) return toast(t('approval.action.selectTransferee'))
  if (type === 'reject' && !text) return toast(t('approval.action.rejectReasonPh'))
  const taskId = detail.value.todoTaskId
  const run = {
    approve: () => approveTask(taskId, text),
    reject: () => rejectTask(taskId, text),
    transfer: () => transferTask(taskId, transferee.value.id, text),
    cancel: () => cancelInstance(detail.value.id, text)
  }[type]
  await runAction(run, {
    success: FORMS.value[type].done,
    then: () => {
      action.value = ''
      // 处理后流程可能已结束或流转给他人，重新加载显示最新进度
      return load()
    }
  })
}

// 选择转交人
const pickerOpen = ref(false)
const userKeyword = ref('')
const users = usePaged((p) => pageIdentityUsers({ ...p, username: userKeyword.value.trim() || undefined }))
const userSub = (u) => [u.username, u.deptName].filter(Boolean).join(' · ')

function openPicker() {
  pickerOpen.value = true
  if (!users.loaded) users.refresh()
}
function clearUserKeyword() {
  userKeyword.value = ''
  users.refresh()
}

function pickUser(u) {
  if (u.id === userState.user?.id) return
  transferee.value = u
  pickerOpen.value = false
}

function toast(title) {
  uni.showToast({ title, icon: 'none' })
}
</script>

<style lang="scss">
.dt {
  &__hero {
    margin: 20rpx 24rpx;
    padding: 28rpx;
    background: #fff;
    border-radius: $l-radius;
    box-shadow: $l-shadow;
  }
  &__person {
    display: flex;
    align-items: center;
  }
  &__avatar {
    flex-shrink: 0;
    width: 72rpx;
    height: 72rpx;
    border-radius: 50%;
    font-size: 30rpx;
    font-weight: 600;
    line-height: 72rpx;
    text-align: center;
    color: $l-purple;
    background: $l-purple-soft;
  }
  &__person-text {
    flex: 1;
    min-width: 0;
    margin: 0 20rpx;
  }
  &__person-name {
    font-size: 28rpx;
    font-weight: 600;
    line-height: 40rpx;
  }
  &__person-time {
    font-size: 24rpx;
    line-height: 34rpx;
    color: $l-text-3;
  }
  &__title {
    margin-top: 24rpx;
    font-size: 38rpx;
    font-weight: 600;
    line-height: 1.4;
    word-break: break-word;
  }
  &__figure {
    margin-top: 16rpx;
  }
  &__figure-label {
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__figure-value {
    font-size: 56rpx;
    font-weight: 700;
    line-height: 1.25;
    font-family: $l-num;
    word-break: break-all;
  }
  &__now {
    display: flex;
    margin-top: 24rpx;
    padding: 20rpx 24rpx;
    border-radius: $l-radius-m;
    color: $l-text-2;
    background: $l-fill;
    &--warning {
      color: #b56200;
      background: $l-warning-soft;
    }
    &--success {
      color: #0b7d4f;
      background: $l-success-soft;
    }
    &--danger {
      color: #c62f34;
      background: $l-danger-soft;
    }
  }
  &__now-main {
    flex: 1;
    min-width: 0;
    margin-left: 16rpx;
  }
  &__now-line + &__now-line {
    margin-top: 12rpx;
  }
  &__now-title {
    font-size: 28rpx;
    font-weight: 600;
    line-height: 36rpx;
  }
  &__now-text {
    margin-top: 6rpx;
    font-size: 26rpx;
    line-height: 1.5;
    white-space: pre-wrap;
    word-break: break-word;
  }
  &__row {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    padding: 16rpx 0;
    font-size: 28rpx;
    line-height: 40rpx;
    &--block {
      display: block;
    }
  }
  &__row-label {
    flex-shrink: 0;
    max-width: 50%;
    margin-right: 24rpx;
    color: $l-text-3;
  }
  &__row-value {
    min-width: 0;
    text-align: right;
    word-break: break-word;
  }
  &__row--block &__row-value {
    margin-top: 8rpx;
    line-height: 1.6;
    text-align: left;
    white-space: pre-wrap;
  }
  &__side {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    min-width: 88rpx;
    height: 88rpx;
    &--hover {
      opacity: 0.6;
    }
  }
  &__side-text {
    margin-top: 4rpx;
    font-size: 22rpx;
    line-height: 30rpx;
    color: $l-text-2;
  }
  .l-footer &__approve {
    flex: 1.6;
  }
  &__retry {
    padding: 0 64rpx;
  }
  &__submit {
    flex: 1;
  }
  &__picker {
    display: flex;
    align-items: center;
    justify-content: space-between;
    height: 84rpx;
  }
  &__count {
    padding-bottom: 12rpx;
    font-size: 22rpx;
    text-align: right;
    color: $l-text-3;
  }
  &__search {
    display: flex;
    align-items: center;
    height: 76rpx;
    padding: 0 24rpx;
    border-radius: $l-radius-m;
    background: $l-fill;
  }
  &__search-input {
    flex: 1;
    min-width: 0;
    height: 76rpx;
    margin-left: 16rpx;
    font-size: 28rpx;
  }
  &__search-clear {
    padding: 20rpx 0 20rpx 20rpx;
  }
  /* 弹层高度减去标题、搜索框和底部安全区 */
  &__users {
    height: calc(80vh - 240rpx - env(safe-area-inset-bottom));
  }
  &__user {
    display: flex;
    align-items: center;
    padding: 20rpx 0;
    border-bottom: 1rpx solid $l-border;
    &--disabled {
      opacity: 0.45;
    }
  }
  &__user-main {
    flex: 1;
    min-width: 0;
    margin-left: 20rpx;
  }
  &__user-name {
    font-size: 28rpx;
    font-weight: 500;
  }
  &__user-self {
    margin-left: 12rpx;
    font-size: 24rpx;
    font-weight: 400;
    color: $l-text-3;
  }
  &__user-sub {
    font-size: 24rpx;
    color: $l-text-3;
  }
}
</style>
