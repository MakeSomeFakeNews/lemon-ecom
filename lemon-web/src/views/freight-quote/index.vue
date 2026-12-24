<template>
  <div class="quote-page">
    <div class="quote-card">
      <div class="page-head">
        <h2>{{ $t('ecomRfq.portal.title') }}</h2>
        <LangSwitch />
      </div>
      <a-spin v-if="loading" class="center" size="large" />
      <a-result v-else-if="error" status="warning" :title="$t('ecomRfq.portal.unavailable')" :sub-title="error" />
      <template v-else>
        <a-alert v-if="!rfq.editable" type="warning" show-icon :message="$t('ecomRfq.portal.closed')" class="block" />
        <a-alert v-else type="info" show-icon :message="$t('ecomRfq.portal.hint', { name: rfq.supplierName, time: rfq.deadline })" class="block" />
        <a-descriptions bordered size="small" :column="{ xs: 1, sm: 2 }" class="block">
          <a-descriptions-item :label="$t('ecomRfq.rfq.rfqNo')">{{ rfq.rfqNo }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.shipFrom')">{{ rfq.shipFrom || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.dest')">{{ [rfq.destCountry, rfq.destWarehouse, rfq.destPostcode].filter(Boolean).join(' · ') }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.boxCount')">{{ rfq.boxCount }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.weight')">{{ qty(rfq.weight, 3) }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.volume')">{{ qty(rfq.volume) }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.volumeDivisor')">{{ rfq.volumeDivisor }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.cargoNature')">{{ rfq.cargoNatures.map((o) => optionLabel('ecom_cargo_nature', o)).join(' / ') || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.cargoDesc')">{{ rfq.cargoDesc || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.expectDays')">{{ rfq.expectDays ?? '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.readyDate')">{{ rfq.readyDate || '-' }}</a-descriptions-item>
          <a-descriptions-item :label="$t('ecomRfq.rfq.deadline')">{{ rfq.deadline }}</a-descriptions-item>
          <a-descriptions-item v-if="rfq.note" :label="$t('ecomRfq.portal.note')" :span="2"><span class="pre">{{ rfq.note }}</span></a-descriptions-item>
        </a-descriptions>
        <h3>{{ $t('ecomRfq.portal.yourQuotes') }}</h3>
        <QuoteEditor v-if="rfq.editable || quotes.length" :quotes="quotes" :transport-modes="modes" :currencies="rfq.currencies" :divisor="rfq.volumeDivisor" :max="rfq.maxQuotes" :disabled="!rfq.editable" />
        <a-empty v-else :description="$t('ecomRfq.quote.empty')" />
        <a-button v-if="rfq.editable" type="primary" size="large" block class="submit" :loading="saving" @click="submit">
          {{ rfq.quotes.length ? $t('ecomRfq.portal.update') : $t('ecomRfq.portal.submit') }}
        </a-button>
      </template>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { message } from 'ant-design-vue'
import LangSwitch from '@/components/LangSwitch.vue'
import QuoteEditor from '@/views/ecom/freight-rfq/QuoteEditor.vue'
import { newQuote, quoteError, quotePayload } from '@/views/ecom/freight-rfq/rfq'
import { openFreightQuote, submitFreightQuote } from '@/api/ecom/freightPublic'
import { isZh, tt } from '@/locales'
import { qty } from '@/utils/number'

/**
 * 物流商报价页（免登录）：/freight-quote#令牌。只显示该询价的货物信息和物流商自己的报价，截止前可以修改；
 * 没有登录状态，字典名称由接口返回，英文界面按语言包翻译
 */
const { t } = useI18n()
const token = decodeURIComponent(location.hash.replace(/^#/, ''))
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const rfq = ref()
const quotes = ref([])
const optionLabel = (type, o) => (isZh() ? o.label : tt(`dict.${type}.${o.value}`, o.label))
const modes = computed(() => rfq.value.transportModes.map((o) => ({ value: o.value, label: optionLabel('ecom_transport_mode', o) })))

async function load() {
  loading.value = true
  try {
    const res = await openFreightQuote(token)
    rfq.value = res
    quotes.value = res.quotes.length ? res.quotes.map((q) => ({ ...newQuote(), ...Object.fromEntries(Object.entries(q).map(([k, v]) => [k, v ?? undefined])) })) : res.editable ? [newQuote()] : []
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
async function submit() {
  const err = quoteError(quotes.value)
  if (err) return message.warning(err)
  saving.value = true
  try {
    await submitFreightQuote(token, quotes.value.map(quotePayload))
    message.success(t('ecomRfq.portal.submitted'))
    await load()
  } catch (e) {
    message.error(e.message)
  } finally {
    saving.value = false
  }
}
onMounted(load)
</script>

<style scoped>
.quote-page {
  min-height: 100vh;
  padding: 24px 12px;
  background: var(--app-bg);
}
.quote-card {
  max-width: 960px;
  margin: 0 auto;
  padding: 24px;
  border-radius: 12px;
  background: var(--app-card);
  box-shadow: var(--app-shadow);
}
.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}
.page-head h2 {
  margin: 0;
}
.center {
  display: block;
  padding: 80px 0;
  text-align: center;
}
.block {
  margin-bottom: 16px;
}
.pre {
  white-space: pre-wrap;
}
.submit {
  margin-top: 16px;
}
</style>
