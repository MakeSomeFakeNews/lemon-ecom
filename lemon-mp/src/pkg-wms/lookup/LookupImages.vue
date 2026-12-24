<template>
  <view>
    <view v-if="loading" class="lk-tip">{{ t('common.loading') }}</view>
    <view v-else-if="!urls.length" class="lk-tip">{{ t('lookup.image.empty') }}</view>
    <view v-else class="li-grid">
      <image v-for="(u, i) in urls" :key="u" :src="u" mode="aspectFill" class="li-img" @click="preview(i)" />
    </view>
  </view>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useI18n } from '@/locales'
import { materialImageUrls } from '@/api/lookup'
import { fileUrl } from '@/utils/request'

/**
 * 商品图片：物料资料中的商品图片（issue #94，第一张为主图，公开文件地址，登录即可读取），点击放大
 */
const props = defineProps({ material: { type: Object, required: true } })
const { t } = useI18n()
const loading = ref(false)
const urls = ref([])

onMounted(async () => {
  const m = props.material
  // 先显示列表中已有的主图，再换成全部图片
  urls.value = m.imageUrl ? [fileUrl(m.imageUrl)] : []
  loading.value = !urls.value.length
  const map = (await materialImageUrls([m.materialId]).catch(() => null)) || {}
  const list = (map[m.materialId] || map[String(m.materialId)] || []).map(fileUrl)
  if (list.length) urls.value = list
  loading.value = false
})

function preview(i) {
  uni.previewImage({ urls: urls.value, current: urls.value[i] })
}
</script>

<style lang="scss">
@import './lookup.scss';

.li-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 16rpx;
  padding-top: 24rpx;
}
.li-img {
  width: calc((100% - 16rpx) / 2);
  height: 320rpx;
  border-radius: $l-radius-m;
  background: $l-fill;
}
</style>
