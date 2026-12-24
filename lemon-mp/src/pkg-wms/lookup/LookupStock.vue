<template>
  <view>
    <view v-if="loading" class="lk-tip">{{ t('common.loading') }}</view>
    <view v-else-if="!rows.length" class="lk-tip">{{ t('lookup.stock.empty') }}</view>
    <block v-else>
      <view class="lk-line">
        <view class="lk-line__head">
          <text class="lk-line__title ls-total">{{ t('lookup.stock.total') }}</text>
          <text class="lk-line__value">{{ qty(total) }} {{ material.unit }}</text>
        </view>
        <view v-if="excluded > 0" class="lk-line__sub">{{ t('lookup.stock.excluded', { n: qty(excluded) }) }}</view>
      </view>
      <view v-for="(r, i) in rows" :key="i" class="lk-line">
        <view class="lk-line__head">
          <text class="lk-line__title">{{ r.warehouseName }}{{ r.locationCode ? ` · ${r.locationCode}` : '' }}</text>
          <text class="lk-line__value">{{ qty(r.qty) }}</text>
        </view>
        <view v-if="subOf(r)" class="lk-line__sub">{{ subOf(r) }}</view>
      </view>
    </block>
    <l-cell v-if="canHistory" icon="history" icon-color="#1677ff" :label="t('lookup.stock.history')" arrow @click="openHistory" />
  </view>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useI18n } from '@/locales'
import { lookupStock } from '@/api/lookup'
import { hasPerm } from '@/store/user'
import { qty } from '@/utils/format'
import { qty4 } from '../mobile'

/**
 * 库存分布：各仓库、库位、批次（有效期、冻结）的数量；有库存查询权限时可联查经营历史（进销存流水）
 */
const props = defineProps({ material: { type: Object, required: true } })
const emit = defineEmits(['leave'])
const { t } = useI18n()
const loading = ref(true)
const rows = ref([])

const total = computed(() => qty4(rows.value.reduce((s, r) => s + (Number(r.qty) || 0), 0)))
/** 搜索结果的库存不含不良品仓、寄售仓，与各仓库合计的差额 */
const excluded = computed(() => qty4(total.value - Number(props.material.qty || 0)))
const canHistory = computed(() => hasPerm('wms:stock:list'))

function subOf(r) {
  return [
    r.batchNo ? t('lookup.stock.batch', { batch: r.batchNo }) : '',
    r.expiryDate ? t('lookup.stock.expiry', { date: r.expiryDate }) : '',
    Number(r.frozenQty) > 0 ? t('lookup.stock.frozen', { n: qty(r.frozenQty) }) : ''
  ]
    .filter(Boolean)
    .join(' · ')
}

onMounted(async () => {
  const list = (await lookupStock(props.material.materialId).catch(() => [])) || []
  rows.value = list.slice().sort((a, b) => Number(b.qty) - Number(a.qty))
  loading.value = false
})

function openHistory() {
  const m = props.material
  emit('leave')
  uni.navigateTo({ url: `/pkg-wms/stock/history?materialId=${m.materialId}&name=${encodeURIComponent(m.name)}` })
}
</script>

<style lang="scss">
@import './lookup.scss';

.ls-total {
  color: $l-text-3;
}
</style>
