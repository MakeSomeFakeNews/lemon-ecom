<template>
  <div>
    <template v-if="detail.status === FbaPlanStatus.CREATED">
      <a-alert type="info" show-icon class="block" :message="$t('ecomFbaInbound.packing.hint')" />
      <div class="block" v-if="submittable">
        <a-space wrap>
          <a-button :type="detail.packingOptions.length ? 'default' : 'primary'" :loading="busy" @click="exec(() => generateFbaPacking(detail.id))">
            <template #icon><InboxOutlined /></template>{{ $t(detail.packingOptions.length ? 'ecomFbaInbound.common.regenerate' : 'ecomFbaInbound.packing.generate') }}
          </a-button>
          <a-tooltip :title="$t('ecomFbaInbound.packing.skipHint')">
            <a-button :disabled="busy" @click="exec(() => generateFbaPlacement(detail.id))">{{ $t('ecomFbaInbound.packing.skip') }}</a-button>
          </a-tooltip>
        </a-space>
      </div>
      <a-card v-for="(o, i) in detail.packingOptions" :key="o.id" size="small" class="option">
        <template #title>
          {{ $t('ecomFbaInbound.packing.optionN', { n: i + 1 }) }}
          <a-tag :color="isExpired(o.expiration) ? 'red' : 'default'" :bordered="false">{{ expireText(o.expiration) }}</a-tag>
        </template>
        <template v-if="submittable" #extra>
          <a-button type="primary" size="small" :disabled="busy" @click="choose(o)">{{ $t('ecomFbaInbound.common.choose') }}</a-button>
        </template>
        <div class="line">
          {{ $t('ecomFbaInbound.common.fee') }}：<b>{{ feeText(o.feeTotal, o.currency) }}</b>
          <template v-if="o.maxWeight != null"> · {{ $t('ecomFbaInbound.packing.weightLimit', { max: qty(o.maxWeight) }) }}</template>
          · <DictTag v-for="s in o.solutions" :key="s" type="ecom_fba_shipping_solution" :value="s" />
        </div>
        <div v-for="d in o.discounts" :key="d.description" class="sub-text">{{ d.description }} {{ feeText(d.amount, d.currency) }}</div>
        <div v-for="(g, n) in o.groups" :key="g.groupId" class="line">
          {{ $t('ecomFbaInbound.box.groupN', { n: n + 1 }) }}：<a-tag v-for="x in g.items" :key="x.sellerSku" class="tag">{{ x.sellerSku }} × {{ qty(x.qty) }}</a-tag>
        </div>
      </a-card>
    </template>
    <template v-else>
      <a-alert v-if="active" type="info" show-icon class="block" :message="$t('ecomFbaInbound.packing.boxHint')" />
      <BoxGroups :detail="detail" :editable="editable" :busy="busy" :run="run" />
      <a-button v-if="editable" type="primary" :loading="busy" @click="exec(() => submitFbaPacking(detail.id))">
        <template #icon><SendOutlined /></template>{{ $t('ecomFbaInbound.packing.submit') }}
      </a-button>
    </template>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { Modal } from 'ant-design-vue'
import { InboxOutlined, SendOutlined } from '@ant-design/icons-vue'
import DictTag from '@/components/DictTag.vue'
import BoxGroups from './BoxGroups.vue'
import { confirmFbaPacking, generateFbaPacking, generateFbaPlacement, submitFbaPacking } from '@/api/ecom/fbaInbound'
import { useUserStore } from '@/store/user'
import { FbaPlanStatus } from '@/constants/enums'
import { qty } from '@/utils/number'
import { expireText, feeText, isExpired } from './fbaPlan'

/** 第 2 步 装箱：生成并选择装箱方案（或跳过，分仓后再装箱）→ 按装箱组填写各箱 → 提交到亚马逊；分仓前可以修改后重新提交 */
const props = defineProps({ detail: { type: Object, required: true }, active: Boolean, busy: Boolean, run: { type: Function, required: true } })
const { t } = useI18n()
const submittable = useUserStore().hasPerm('ecom:fbaInbound:submit')
const editable = computed(() => submittable && [FbaPlanStatus.PACKING, FbaPlanStatus.PACKED].includes(props.detail.status))
const exec = (fn) => props.run(fn).catch(() => {})

function choose(o) {
  Modal.confirm({
    title: t('ecomFbaInbound.packing.confirmTitle'),
    content: t('ecomFbaInbound.packing.confirmContent', { fee: feeText(o.feeTotal, o.currency) }),
    onOk: () => props.run(() => confirmFbaPacking(props.detail.id, o.id, o.feeTotal))
  })
}
</script>

<style scoped>
.block {
  margin-bottom: 16px;
}
.option {
  margin-bottom: 12px;
}
.line {
  margin-bottom: 6px;
}
.tag {
  margin: 2px 6px 2px 0;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
