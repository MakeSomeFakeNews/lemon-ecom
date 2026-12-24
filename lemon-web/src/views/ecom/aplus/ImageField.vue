<template>
  <div class="image-field">
    <a-spin :spinning="uploading">
      <div class="thumb" :class="{ readonly }" :style="{ aspectRatio: `${width} / ${height}` }" @click="pick">
        <img v-if="url" :src="url" :alt="value?.altText" />
        <span v-else-if="value?.uploadDestinationId" class="hint" :title="value.uploadDestinationId">{{ $t('ecomAplus.image.noPreview') }}</span>
        <span v-else class="hint"><PictureOutlined /> {{ width }} × {{ height }}</span>
      </div>
    </a-spin>
    <input ref="fileRef" type="file" accept="image/jpeg,image/png" hidden @change="onFile" />
    <template v-if="value?.uploadDestinationId">
      <a-input v-if="!readonly" :value="value.altText" size="small" :maxlength="100" :placeholder="$t('ecomAplus.image.alt')" @change="(e) => emit('update:value', { ...value, altText: e.target.value })" />
      <div v-else class="hint">{{ value.altText }}</div>
      <a v-if="!readonly" class="remove" @click="emit('update:value', undefined)">{{ $t('ecomAplus.image.remove') }}</a>
    </template>
  </div>
</template>

<script setup>
import { computed, inject, ref } from 'vue'
import { message } from 'ant-design-vue'
import { PictureOutlined } from '@ant-design/icons-vue'
import { uploadAplusImage } from '@/api/ecom/aplus'
import { t } from '@/locales'
import { toImage } from './modules'

/** A+ 图片：点击上传（直接传到亚马逊），不小于模块要求的尺寸、按比例居中裁剪；预览图由页面的 aplusImages 提供 */
const props = defineProps({ value: Object, width: { type: Number, required: true }, height: { type: Number, required: true }, readonly: Boolean })
const emit = defineEmits(['update:value'])
const { images, storeId } = inject('aplusImages')
const fileRef = ref()
const uploading = ref(false)
const url = computed(() => images.value[props.value?.uploadDestinationId]?.url)

function pick() {
  if (props.readonly) return
  if (!storeId.value) {
    message.warning(t('ecomAplus.form.storeFirst'))
    return
  }
  fileRef.value.click()
}
const sizeOf = (file) =>
  new Promise((resolve, reject) => {
    const img = new Image()
    const src = URL.createObjectURL(file)
    img.onload = () => (URL.revokeObjectURL(src), resolve(img))
    img.onerror = () => (URL.revokeObjectURL(src), reject(new Error(t('ecomAplus.image.invalid'))))
    img.src = src
  })
async function onFile(e) {
  const file = e.target.files[0]
  e.target.value = ''
  if (!file) return
  try {
    const size = await sizeOf(file)
    if (size.width < props.width || size.height < props.height) {
      message.error(t('ecomAplus.image.tooSmall', { w: props.width, h: props.height }))
      return
    }
  } catch (err) {
    message.error(err.message)
    return
  }
  uploading.value = true
  try {
    const img = await uploadAplusImage(storeId.value, file)
    images.value = { ...images.value, [img.uploadId]: img }
    emit('update:value', toImage(img, props.width, props.height, props.value?.altText))
  } finally {
    uploading.value = false
  }
}
</script>

<style scoped>
.image-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  width: 100%;
}
.thumb {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  max-height: 260px;
  overflow: hidden;
  border: 1px dashed var(--app-border);
  border-radius: 6px;
  background: var(--app-hover);
  cursor: pointer;
}
.thumb.readonly {
  cursor: default;
}
.thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.hint {
  padding: 4px;
  color: var(--app-text-3);
  font-size: 12px;
  text-align: center;
}
.remove {
  font-size: 12px;
}
</style>
