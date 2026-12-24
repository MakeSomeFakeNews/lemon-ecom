<template>
  <view>
    <view v-if="expired" class="pwd__tip">
      <l-icon name="lock" :size="44" color="#b56200" />
      <view class="pwd__tip-main">
        <view class="pwd__tip-title">{{ byAdmin ? t('password.resetTitle') : t('password.expiredTitle') }}</view>
        <view class="pwd__tip-text">{{ byAdmin ? t('password.resetTip') : t('password.expiredTip') }}</view>
      </view>
    </view>
    <l-card>
      <l-field :label="t('common.password.old')" required>
        <view class="pwd__row">
          <input v-model="form.oldPassword" class="l-input" :password="!shown.oldPassword" :placeholder="t('common.pleaseInput')" placeholder-class="l-placeholder" />
          <view class="pwd__eye" @click="toggle('oldPassword')"><l-icon :name="shown.oldPassword ? 'eye' : 'eye-off'" :size="38" color="#8893a5" /></view>
        </view>
      </l-field>
      <l-field :label="t('common.password.new')" required>
        <view class="pwd__row">
          <input v-model="form.newPassword" class="l-input" :password="!shown.newPassword" :placeholder="t('common.pleaseInput')" placeholder-class="l-placeholder" />
          <view class="pwd__eye" @click="toggle('newPassword')"><l-icon :name="shown.newPassword ? 'eye' : 'eye-off'" :size="38" color="#8893a5" /></view>
        </view>
      </l-field>
      <!-- 输入时逐条显示是否满足 -->
      <view v-if="rules.length" class="pwd__rules">
        <view class="pwd__rules-title">{{ t('password.rulesTitle') }}</view>
        <view v-for="r in rules" :key="r.key" class="pwd__rule">
          <l-icon :name="r.ok ? 'circle-check' : 'circle-alert'" :size="30" :color="r.ok ? '#12a86b' : form.newPassword ? '#e5484d' : '#b6bfcc'" />
          <text class="pwd__rule-text" :class="{ 'pwd__rule-text--ok': r.ok, 'pwd__rule-text--bad': !r.ok && form.newPassword }">{{ r.text }}</text>
        </view>
      </view>
      <l-field :label="t('common.password.confirm')" required>
        <view class="pwd__row">
          <input v-model="form.confirm" class="l-input" :password="!shown.confirm" :placeholder="t('common.pleaseInput')" placeholder-class="l-placeholder" confirm-type="done" @confirm="submit" @focus="confirmBlurred = false" @blur="confirmBlurred = true" />
          <view class="pwd__eye" @click="toggle('confirm')"><l-icon :name="shown.confirm ? 'eye' : 'eye-off'" :size="38" color="#8893a5" /></view>
        </view>
      </l-field>
      <view v-if="mismatch" class="pwd__error">{{ t('common.password.mismatch') }}</view>
    </l-card>
    <view class="pwd__btn">
      <button class="l-btn" :loading="busy" :disabled="busy" @click="submit">{{ t('common.save') }}</button>
    </view>
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { useI18n } from '@/locales'
import { PasswordComplexity } from '@web/constants/enums'
import { changePassword, getConfig } from '@/api/auth'
import { useTitle } from '@/composables/useTitle'
import { userState } from '@/store/user'

/** 修改密码；登录后要求修改的（管理员设置的密码、已过期）从登录进入，带 expired=1 */
const { t } = useI18n()
useTitle('common.mine.password')
const expired = ref(false)
const busy = ref(false)
const form = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const shown = reactive({ oldPassword: false, newPassword: false, confirm: false })
const toggle = (field) => (shown[field] = !shown[field])
/** 密码是否由管理员设置（新增用户、重置密码），否则是超过有效期 */
const byAdmin = computed(() => userState.user?.pwdReset === 1)

onLoad((q) => {
  expired.value = q.expired === '1'
  // 读取失败时不显示规则，由后端校验
  getConfig()
    .then((c) => (config.value = c))
    .catch(() => {})
})

/** 密码规则，与后端 PasswordPolicy、PasswordComplexity 一致 */
const MAX_LENGTH = 32
const PARTS = {
  letter: /[A-Za-z]/,
  upper: /[A-Z]/,
  lower: /[a-z]/,
  digit: /\d/,
  symbol: /[^A-Za-z\d]/
}
const COMPLEXITY = {
  [PasswordComplexity.LETTER_DIGIT]: ['letter', 'digit'],
  [PasswordComplexity.MIXED_CASE_DIGIT]: ['upper', 'lower', 'digit'],
  [PasswordComplexity.LETTER_DIGIT_SYMBOL]: ['letter', 'digit', 'symbol']
}
const config = ref(null)
const rules = computed(() => {
  if (!config.value) return []
  const pwd = form.newPassword
  const min = config.value.passwordMinLength
  return [
    { key: 'length', text: t('password.rule.length', { min, max: MAX_LENGTH }), ok: pwd.length >= min && pwd.length <= MAX_LENGTH },
    ...(COMPLEXITY[config.value.passwordComplexity] || []).map((k) => ({ key: k, text: t('password.rule.' + k), ok: PARTS[k].test(pwd) })),
    { key: 'different', text: t('password.rule.different'), ok: !!pwd && pwd !== form.oldPassword }
  ]
})

const confirmBlurred = ref(false)
/** 离开输入框后，或输入长度已足够时提示不一致 */
const mismatch = computed(() => !!form.confirm && form.confirm !== form.newPassword && (confirmBlurred.value || form.confirm.length >= form.newPassword.length))

async function submit() {
  if (busy.value) return
  if (!form.oldPassword) return toast(t('common.required', { name: t('common.password.old') }))
  if (!form.newPassword) return toast(t('common.required', { name: t('common.password.new') }))
  const unmet = rules.value.find((r) => !r.ok)
  if (unmet) return toast(t('password.notMet', { rule: unmet.text }))
  if (form.newPassword !== form.confirm) return toast(t('common.password.mismatch'))
  busy.value = true
  try {
    await changePassword({ oldPassword: form.oldPassword, newPassword: form.newPassword })
  } catch {
    busy.value = false
    return
  }
  if (userState.user) userState.user.pwdReset = 0
  uni.showToast({ title: t('common.password.done'), icon: 'success' })
  // 登录时要求修改密码的，改完进入工作台；直接打开本页（没有上一页）时回到「我的」。离开前按钮保持禁用，避免重复提交
  setTimeout(() => {
    if (expired.value) uni.switchTab({ url: '/pages/index/index' })
    else if (getCurrentPages().length > 1) uni.navigateBack()
    else uni.switchTab({ url: '/pages/mine/index' })
  }, 1000)
}

function toast(title) {
  uni.showToast({ title, icon: 'none' })
}
</script>

<style lang="scss">
.pwd {
  &__tip {
    display: flex;
    align-items: center;
    margin: 20rpx 24rpx;
    padding: 28rpx;
    border-radius: $l-radius;
    color: #b56200;
    background: $l-warning-soft;
  }
  &__tip-main {
    flex: 1;
    min-width: 0;
    margin-left: 24rpx;
  }
  &__tip-title {
    font-size: 30rpx;
    font-weight: 600;
  }
  &__tip-text {
    margin-top: 4rpx;
    font-size: 26rpx;
  }
  &__row {
    display: flex;
    align-items: center;
    .l-input {
      flex: 1;
      min-width: 0;
    }
  }
  &__eye {
    margin-right: -24rpx;
    padding: 23rpx 24rpx;
  }
  &__rules {
    display: flex;
    flex-wrap: wrap;
    gap: 8rpx 32rpx;
    padding: 4rpx 0 16rpx;
  }
  &__rules-title {
    width: 100%;
    font-size: 24rpx;
    color: $l-text-3;
  }
  &__rule {
    display: flex;
    align-items: center;
  }
  &__rule-text {
    margin-left: 8rpx;
    font-size: 24rpx;
    color: $l-text-3;
    &--ok {
      color: #0b7d4f;
    }
    &--bad {
      color: #c62f34;
    }
  }
  &__error {
    font-size: 24rpx;
    color: #c62f34;
  }
  &__btn {
    margin: 40rpx 24rpx;
  }
}
</style>
