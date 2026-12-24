<template>
  <view>
    <template v-if="model">
      <l-card :title="model.name">
        <view v-if="!fields.length" class="l-muted">{{ t('approval.start.noForm') }}</view>
        <view v-for="f in fields" :id="'sf-' + f.field" :key="f.field">
          <l-field :label="f.label" :required="!!f.required">
            <template v-if="f.type === FormFieldType.TEXTAREA">
              <textarea
                class="l-textarea"
                :value="form[f.field]"
                :placeholder="f.placeholder || t('common.pleaseInput')"
                placeholder-class="l-placeholder"
                :maxlength="TEXTAREA_MAX"
                :cursor-spacing="140"
                @input="(e) => set(f, e.detail.value)"
                @blur="check(f)"
              />
              <view v-if="(form[f.field] || '').length > TEXTAREA_MAX * 0.8" class="sf__count">{{ form[f.field].length }}/{{ TEXTAREA_MAX }}</view>
            </template>
            <input
              v-else-if="f.type === FormFieldType.NUMBER"
              class="l-input l-num"
              type="digit"
              :value="form[f.field]"
              :placeholder="f.placeholder || t('approval.start.inputNumber')"
              placeholder-class="l-placeholder sf__number-ph"
              :cursor-spacing="140"
              @input="(e) => set(f, e.detail.value)"
              @blur="check(f)"
            />
            <view v-else-if="f.type === FormFieldType.DATE" class="sf__picker">
              <picker mode="date" :value="form[f.field] || today()" class="sf__picker-main" @change="(e) => set(f, e.detail.value)">
                <view class="sf__picked">
                  <l-icon name="calendar" :size="34" color="#8893a5" />
                  <text class="sf__picked-text sf__picked-text--icon" :class="{ 'l-placeholder': !form[f.field] }">{{ form[f.field] || f.placeholder || t('approval.start.selectDate') }}</text>
                </view>
              </picker>
              <view v-if="form[f.field]" class="sf__clear" @click="set(f, '')"><l-icon name="circle-x" :size="34" color="#b6bfcc" /></view>
              <l-icon v-else name="chevron-right" :size="32" color="#b6bfcc" />
            </view>
            <!-- 单选：选项少时直接点选，多时用选择器 -->
            <view v-else-if="isPills(f)" class="sf__pills">
              <view v-for="o in f.options" :key="o" class="sf__pill" :class="{ 'sf__pill--active': form[f.field] === o }" @click="toggle(f, o)">{{ o }}</view>
            </view>
            <view v-else-if="f.type === FormFieldType.SELECT" class="sf__picker">
              <picker mode="selector" :range="f.options || []" :value="optionIndex(f)" class="sf__picker-main" @change="(e) => set(f, f.options[e.detail.value])">
                <view class="sf__picked">
                  <text class="sf__picked-text" :class="{ 'l-placeholder': !form[f.field] }">{{ form[f.field] || f.placeholder || t('common.pleaseSelect') }}</text>
                </view>
              </picker>
              <view v-if="form[f.field]" class="sf__clear" @click="set(f, '')"><l-icon name="circle-x" :size="34" color="#b6bfcc" /></view>
              <l-icon v-else name="chevron-down" :size="32" color="#b6bfcc" />
            </view>
            <input
              v-else
              class="l-input"
              :value="form[f.field]"
              :placeholder="f.placeholder || t('common.pleaseInput')"
              placeholder-class="l-placeholder"
              :maxlength="INPUT_MAX"
              :cursor-spacing="140"
              @input="(e) => set(f, e.detail.value)"
              @blur="check(f)"
            />
          </l-field>
          <view v-if="errors[f.field]" class="sf__error">
            <l-icon name="circle-alert" :size="28" color="#e5484d" />
            <text class="sf__error-text">{{ errors[f.field] }}</text>
          </view>
        </view>
      </l-card>
      <view class="l-footer-space" />
      <view class="l-footer">
        <button class="l-btn" :loading="busy" :disabled="busy" @click="submit">{{ t('common.submit') }}</button>
      </view>
    </template>
    <l-empty v-else-if="failed" icon="circle-alert" :text="t('approval.start.loadFailed')">
      <button class="l-btn l-btn--ghost sf__retry" @click="load">{{ t('approval.retry') }}</button>
    </l-empty>
    <l-skeleton v-else :rows="2" />
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { FormFieldType } from '@web/constants/enums'
import { getStartModel, startInstance } from '@/api/workflow'
import { runAction } from '@/composables/useAction'
import { useTitle } from '@/composables/useTitle'
import { requestSubscribe } from '@/utils/subscribe'
import { openEntry } from '@/config/entries'
import { ensureLogin } from '@/utils/session'
import { today } from '@/utils/format'

/** 与后端 FormFieldType 的校验一致：单行文本 200 字、多行 2000 字，数字绝对值不超过 1 万亿 */
const INPUT_MAX = 200
const TEXTAREA_MAX = 2000
const MAX_NUMBER = 1e12
const NUMBER_RE = /^[+-]?(\d+(\.\d*)?|\.\d+)$/

const { t } = useI18n()
useTitle('approval.start.title')
const model = ref(null)
const failed = ref(false)
const busy = ref(false)
const form = reactive({})
/** 字段标识 → 错误提示，显示在字段下方 */
const errors = reactive({})
const fields = computed(() => model.value?.form || [])

const key = ref('')
onLoad(async (q) => {
  key.value = decodeURIComponent(q.key || '')
  if (await ensureLogin()) load()
})

async function load() {
  failed.value = false
  try {
    model.value = await getStartModel(key.value)
    uni.setNavigationBarTitle({ title: t('approval.start.formTitle', { name: model.value.name }) })
  } catch {
    failed.value = true
  }
}

/** 选项不超过 6 个且都不长时平铺 */
const isPills = (f) => f.type === FormFieldType.SELECT && f.options?.length > 0 && f.options.length <= 6 && f.options.every((o) => o.length <= 14)
const optionIndex = (f) => Math.max(0, (f.options || []).indexOf(form[f.field]))

function set(f, value) {
  form[f.field] = value
  errors[f.field] = ''
}
/** 再点一次取消选择 */
const toggle = (f, option) => set(f, form[f.field] === option ? '' : option)

const isBlank = (v) => v === undefined || v === null || String(v).trim() === ''

/** 校验一个字段：{ error } 或 { value }，未填写的选填项都没有；数字转为数值 */
function parse(f) {
  const raw = form[f.field]
  if (isBlank(raw)) {
    if (!f.required) return {}
    const select = f.type === FormFieldType.SELECT || f.type === FormFieldType.DATE
    return { error: t(select ? 'common.selectRequired' : 'common.required', { name: f.label }) }
  }
  const value = String(raw).trim()
  if (f.type === FormFieldType.NUMBER) {
    if (!NUMBER_RE.test(value)) return { error: t('approval.start.mustNumber', { name: f.label }) }
    const n = Number(value)
    return Math.abs(n) > MAX_NUMBER ? { error: t('approval.start.outRange', { name: f.label }) } : { value: n }
  }
  if (f.type === FormFieldType.INPUT || f.type === FormFieldType.TEXTAREA || !f.type) {
    const max = f.type === FormFieldType.TEXTAREA ? TEXTAREA_MAX : INPUT_MAX
    if (value.length > max) return { error: t('approval.start.tooLong', { name: f.label, n: max }) }
  }
  return { value }
}

/** 离开输入框时检查格式；没填的等提交时再提示 */
function check(f) {
  if (!isBlank(form[f.field])) errors[f.field] = parse(f).error || ''
}

/** 校验全部字段并整理提交的值，未填写的不提交；有错误时逐项标出并滚动到第一项，返回 null */
function collect() {
  const data = {}
  const invalid = []
  for (const f of fields.value) {
    const { error, value } = parse(f)
    errors[f.field] = error || ''
    if (error) invalid.push(f)
    else if (value !== undefined) data[f.field] = value
  }
  if (!invalid.length) return data
  const first = invalid[0]
  uni.showToast({ title: invalid.length > 1 ? t('approval.start.fixErrors', { n: invalid.length }) : errors[first.field], icon: 'none' })
  uni
    .createSelectorQuery()
    .select('#sf-' + first.field)
    .boundingClientRect()
    .selectViewport()
    .scrollOffset()
    .exec(([rect, view]) => rect && uni.pageScrollTo({ scrollTop: Math.max(0, rect.top + view.scrollTop - 80), duration: 200 }))
  return null
}

async function submit() {
  // 流程结束时通知发起人，在点击时申请订阅授权
  requestSubscribe()
  const formData = collect()
  if (!formData) return
  busy.value = true
  try {
    await runAction(() => startInstance({ modelKey: model.value.modelKey, formData }), {
      confirm: t('approval.start.confirm'),
      success: t('approval.start.submitted'),
      // 提交后进入审批页的「我发起的」
      then: () => new Promise((resolve) => setTimeout(() => resolve(openEntry({ tab: true, url: '/pages/approval/index' }, '/workflow/mine')), 800))
    })
  } finally {
    busy.value = false
  }
}
</script>

<style lang="scss">
.sf {
  &__error {
    display: flex;
    align-items: center;
    padding-bottom: 12rpx;
  }
  &__error-text {
    flex: 1;
    margin-left: 8rpx;
    font-size: 24rpx;
    color: #c62f34;
  }
  &__number-ph {
    font-weight: 400;
  }
  &__count {
    padding-bottom: 12rpx;
    font-size: 22rpx;
    text-align: right;
    color: $l-text-3;
  }
  &__picker {
    display: flex;
    align-items: center;
  }
  &__picker-main {
    flex: 1;
    min-width: 0;
  }
  &__picked {
    display: flex;
    align-items: center;
    min-height: 84rpx;
  }
  &__picked-text {
    flex: 1;
    min-width: 0;
    line-height: 40rpx;
    &--icon {
      margin-left: 16rpx;
    }
  }
  &__clear {
    padding: 24rpx 0 24rpx 24rpx;
  }
  &__pills {
    display: flex;
    flex-wrap: wrap;
    gap: 16rpx;
    padding: 16rpx 0;
  }
  &__pill {
    padding: 14rpx 28rpx;
    border-radius: $l-radius-m;
    font-size: 28rpx;
    line-height: 44rpx;
    background: #fff;
    &--active {
      font-weight: 600;
      color: #fff;
      background: $l-primary;
    }
  }
  &__retry {
    padding: 0 64rpx;
  }
}
</style>
