<template>
  <component
    :is="page ? SubPage : Drawer"
    :open="state.open"
    :title="state.isEdit ? editTitle : createTitle"
    :width="width"
    destroy-on-close
    @close="state.close"
  >
    <a-spin :spinning="state.loading">
      <slot />
    </a-spin>
    <template #footer>
      <div ref="footer" class="drawer-footer">
        <span v-if="!readonly" class="shortcut-hint">{{ $t('components.formDrawer.shortcut', { key: shortcut }) }}</span>
        <span v-else class="shortcut-hint" />
        <a-button @click="state.close">{{ $t('common.action.cancel') }}</a-button>
        <!-- actions：替换「保存」按钮（如「保存草稿」「审核」），插槽参数 saving、loading -->
        <slot name="actions" :saving="state.saving" :loading="state.loading || submitDisabled">
          <a-button type="primary" :loading="state.saving" :disabled="state.loading || submitDisabled" @click="state.submit">{{ $t('common.action.save') }}</a-button>
        </slot>
      </div>
    </template>
  </component>
</template>

<script setup>
import { reactive, ref, watch } from 'vue'
import { Drawer } from 'ant-design-vue'
import { t } from '@/locales'
import SubPage from './SubPage.vue'

/**
 * 新增 / 编辑抽屉，drawer 传入 useFormDrawer() 的返回值；表单内容放在默认插槽。
 * 复杂表单（明细行多、字段多）加 page，以子页的形式占满内容区显示；底部按钮可用 actions 插槽替换「保存」；
 * 只读查看（actions 插槽中不显示保存按钮）时加 readonly，不显示快捷保存的提示
 */
const props = defineProps({
  drawer: { type: Object, required: true },
  createTitle: { type: String, default: () => t('common.action.add') },
  editTitle: { type: String, default: () => t('common.action.edit') },
  width: { type: String, default: 'min(640px, 100vw)' },
  page: Boolean,
  submitDisabled: Boolean,
  readonly: Boolean
})

// 解包 useFormDrawer 返回的 ref，模板中直接使用
const state = reactive(props.drawer)
const shortcut = /Mac|iPhone|iPad/.test(navigator.platform) ? '⌘' : 'Ctrl'

// 按实际可操作的页脚判断层级，覆盖在上面的详情页、普通抽屉和确认框也会挡住快捷保存。
const footer = ref()
function onKeydown(e) {
  if (e.defaultPrevented || e.repeat || e.isComposing || e.key !== 'Enter' || !(e.ctrlKey || e.metaKey)) return
  if (!state.open || props.readonly || !footer.value) return
  const { x, y, width, height } = footer.value.getBoundingClientRect()
  if (!footer.value.contains(document.elementFromPoint(x + width / 2, y + height / 2))) return
  e.preventDefault()
  if (!props.submitDisabled) state.submit()
}
watch(() => state.open, (open, _, onCleanup) => {
  if (!open) return
  window.addEventListener('keydown', onKeydown)
  onCleanup(() => window.removeEventListener('keydown', onKeydown))
}, { immediate: true })
</script>

<style scoped>
.shortcut-hint {
  margin-right: auto;
  align-self: center;
  color: var(--app-text-3);
  font-size: 12px;
}
@media (max-width: 767px) {
  .shortcut-hint {
    display: none;
  }
}
</style>
