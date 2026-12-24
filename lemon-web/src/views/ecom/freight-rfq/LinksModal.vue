<template>
  <a-modal v-model:open="open" :title="$t('ecomRfq.link.title')" width="min(760px, 100vw)" :footer="null" :mask-closable="false">
    <a-alert type="warning" show-icon :message="$t('ecomRfq.link.onceHint')" class="tip" />
    <div v-for="l in links" :key="l.rfqSupplierId" class="link">
      <div class="link-head">
        <b>{{ l.supplierName }}</b>
        <span class="sub-text">{{ $t('ecomRfq.link.expire', { time: l.expireTime }) }}</span>
      </div>
      <a-input-group compact class="link-row">
        <a-input :value="quoteUrl(l.quoteToken)" readonly class="link-input" @focus="(e) => e.target.select()" />
        <a-button type="primary" @click="copyText(quoteUrl(l.quoteToken))"><template #icon><CopyOutlined /></template>{{ $t('common.action.copy') }}</a-button>
      </a-input-group>
    </div>
    <a-button v-if="links.length > 1" block @click="copyText(links.map((l) => `${l.supplierName}\n${quoteUrl(l.quoteToken)}`).join('\n\n'))">{{ $t('ecomRfq.link.copyAll') }}</a-button>
  </a-modal>
</template>

<script setup>
import { ref } from 'vue'
import { CopyOutlined } from '@ant-design/icons-vue'
import { copyText, quoteUrl } from './rfq'

/** 新生成的报价链接：令牌只返回这一次，关闭后只能重新生成。ref 调用 open(links) */
const open = ref(false)
const links = ref([])
defineExpose({
  open: (list) => {
    links.value = [].concat(list)
    open.value = true
  }
})
</script>

<style scoped>
.tip,
.link {
  margin-bottom: 16px;
}
.link-head {
  display: flex;
  justify-content: space-between;
  margin-bottom: 6px;
}
.link-row {
  display: flex;
}
.link-input {
  flex: 1;
}
.sub-text {
  color: var(--app-text-3);
  font-size: 12px;
}
</style>
