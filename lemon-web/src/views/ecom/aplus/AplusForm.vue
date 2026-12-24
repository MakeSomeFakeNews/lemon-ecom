<template>
  <FormDrawer page :drawer="drawer" :create-title="$t('ecomAplus.form.add')" :edit-title="$t('ecomAplus.form.edit')">
    <a-form ref="formRef" :model="form" :rules="rules" layout="vertical">
      <a-row :gutter="16">
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('ecomAplus.common.store')" name="storeId">
            <StoreSelect v-model:value="form.storeId" :platform="EcomPlatform.AMAZON" :disabled="isEdit || hasImages" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="8">
          <a-form-item :label="$t('ecomAplus.common.name')" name="name" :extra="$t('ecomAplus.form.nameExtra')"><a-input v-model:value="form.name" :maxlength="100" /></a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="4">
          <a-form-item :label="$t('ecomAplus.common.locale')" name="locale">
            <a-select v-model:value="form.locale" show-search :options="localeOptions" />
          </a-form-item>
        </a-col>
        <a-col :xs="24" :sm="12" :lg="6">
          <a-form-item :label="$t('common.field.remark')" name="remark"><a-input v-model:value="form.remark" :maxlength="255" /></a-form-item>
        </a-col>
        <a-col :span="24">
          <a-form-item :label="$t('ecomAplus.form.asins')" name="asins" :extra="$t('ecomAplus.form.asinsExtra')">
            <a-select v-model:value="form.asins" mode="tags" :token-separators="[',', ' ', '\n', '\t']" :open="false" @change="normalizeAsins" />
          </a-form-item>
        </a-col>
      </a-row>

      <div class="section-title">{{ $t('ecomAplus.form.modules', { n: modules.length, max: MAX_MODULES }) }}</div>
      <a-card v-for="(m, i) in modules" :key="i" size="small" class="module">
        <template #title>{{ i + 1 }}. {{ moduleName(m.contentModuleType) }}</template>
        <template #extra>
          <a-button type="text" size="small" :disabled="i === 0" @click="move(i, -1)"><ArrowUpOutlined /></a-button>
          <a-button type="text" size="small" :disabled="i === modules.length - 1" @click="move(i, 1)"><ArrowDownOutlined /></a-button>
          <a-popconfirm :title="$t('ecomAplus.form.deleteModule')" @confirm="modules.splice(i, 1)">
            <a-button type="text" size="small" danger><DeleteOutlined /></a-button>
          </a-popconfirm>
        </template>
        <ModuleBody :module="m" />
      </a-card>
      <a-dropdown v-if="modules.length < MAX_MODULES">
        <a-button type="dashed" block><template #icon><PlusOutlined /></template>{{ $t('ecomAplus.form.addModule') }}</a-button>
        <template #overlay>
          <a-menu @click="({ key }) => modules.push(newModule(key))">
            <a-menu-item v-for="type in Object.keys(MODULES)" :key="type">{{ moduleName(type) }}</a-menu-item>
          </a-menu>
        </template>
      </a-dropdown>
    </a-form>
  </FormDrawer>
</template>

<script setup>
import { computed, provide, ref } from 'vue'
import { ArrowDownOutlined, ArrowUpOutlined, DeleteOutlined, PlusOutlined } from '@ant-design/icons-vue'
import FormDrawer from '@/components/FormDrawer.vue'
import StoreSelect from '@/components/ecom/StoreSelect.vue'
import ModuleBody from './ModuleBody.vue'
import { addAplus, getAplus, updateAplus } from '@/api/ecom/aplus'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { EcomPlatform } from '@/constants/enums'
import { t, tt } from '@/locales'
import { LOCALES, MAX_MODULES, MODULES, cleanDocument, ensureDocument, newDocument, newModule } from './modules'

/** A+ 页面编辑：基本信息、关联 ASIN、模块。保存在本地，之后再保存到亚马逊 / 提交审核。openCreate(storeId?)、openEdit(record) */
const emit = defineEmits(['success'])
const images = ref({})
const drawer = useFormDrawer({
  emptyForm: () => ({ id: undefined, storeId: undefined, name: '', locale: 'en-US', asins: [], remark: '', document: newDocument() }),
  fetch: async (record) => {
    const d = await getAplus(record.id)
    images.value = Object.fromEntries((d.images || []).map((i) => [i.uploadId, i]))
    return { id: d.id, storeId: d.storeId, name: d.name, locale: d.locale, asins: d.asinList || [], remark: d.remark, document: ensureDocument(d.document) }
  },
  create: addAplus,
  update: updateAplus,
  toPayload: (f) => ({ storeId: f.storeId, name: f.name, locale: f.locale, asins: f.asins, remark: f.remark || undefined, document: cleanDocument(f.document) }),
  successMessage: () => t('ecomAplus.form.saved'),
  onSuccess: () => emit('success')
})
const { form, formRef, isEdit } = drawer
provide('aplusImages', { images, storeId: computed(() => form.value.storeId) })

const modules = computed(() => form.value.document.contentModuleList)
/** 图片属于店铺，已上传后不能换店铺 */
const hasImages = computed(() => Object.keys(images.value).length > 0)
const localeOptions = computed(() => [...new Set([...LOCALES, form.value.locale].filter(Boolean))].map((v) => ({ value: v, label: v })))
const moduleName = (type) => tt(`ecomAplus.moduleType.${type}`, type)
const required = (key) => ({ required: true, message: t('common.rule.required', { name: t(key) }) })
const rules = {
  storeId: [required('ecomAplus.common.store')],
  name: [{ ...required('ecomAplus.common.name'), whitespace: true }],
  locale: [required('ecomAplus.common.locale')],
  asins: [{ validator: (_, v) => ((v || []).every((a) => /^[A-Z0-9]{10}$/.test(a)) ? Promise.resolve() : Promise.reject(t('ecomAplus.form.asinRule'))) }]
}
function normalizeAsins(v) {
  form.value.asins = [...new Set(v.map((a) => a.trim().toUpperCase()).filter(Boolean))]
}
function move(i, step) {
  const list = modules.value
  ;[list[i], list[i + step]] = [list[i + step], list[i]]
}
function openCreate(storeId) {
  images.value = {}
  return drawer.openCreate({ storeId })
}
function openEdit(record) {
  images.value = {}
  return drawer.openEdit(record)
}
defineExpose({ openCreate, openEdit })
</script>

<style scoped>
.section-title {
  margin: 8px 0 12px;
  font-weight: 600;
}
.module {
  margin-bottom: 12px;
}
</style>
