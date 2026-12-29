import { computed, ref } from 'vue'
import { Modal, message } from 'ant-design-vue'
import { t } from '@/locales'
import { useLatest } from './useLatest'
import { useRecordWrites } from './useRecordWrites'

/** 提交时默认去掉的只读字段 */
const READONLY_FIELDS = ['createTime', 'updateTime', 'children']

const omit = (obj, keys) => Object.fromEntries(Object.entries(obj).filter(([k]) => !keys.includes(k)))

let prefilling = false
/**
 * 在 fn 中（同步部分）打开的表单视为已修改：数据不是用户在表单里录入的，而是预先填入的（如智能录入的识别结果），
 * 直接关闭也要二次确认，避免丢失。fn 必须同步调用 openCreate（之前不能有 await）
 */
export function asPrefilled(fn) {
  prefilling = true
  try {
    return fn()
  } finally {
    prefilling = false
  }
}

/**
 * 新增 / 编辑抽屉表单的通用逻辑，配合 FormDrawer 组件使用：
 * - openCreate / openEdit 打开表单，编辑时可通过 fetch 加载详情
 * - submit 校验并保存，根据是否有 id 调用 create / update；多种提交方式可调用 submitAs(mode)
 * - 有未保存的修改时关闭会二次确认（asPrefilled 中打开的表单始终视为已修改）；Ctrl / ⌘ + Enter 快捷保存
 *
 * @param {object}   options
 * @param {Function} options.emptyForm  返回空表单
 * @param {Function} [options.beforeOpen] (record | null) => Promise，打开前加载下拉选项等依赖数据
 * @param {Function} [options.fetch]    (record) => Promise<详情>，不传则直接使用表格行数据
 * @param {Function} options.create     (payload, mode) => Promise
 * @param {Function} options.update     (id, payload, mode) => Promise
 * @param {Function} [options.beforeSubmit] (form) => boolean，提交前检查，返回 false 时不提交（自行提示原因）
 * @param {Function} [options.toPayload] (form) => 提交数据，默认去掉 id 和只读字段
 * @param {Function} [options.onSuccess] 保存成功后回调，一般用于刷新列表
 * @param {string|Function} [options.successMessage] 保存成功的提示，函数接收本次 create / update 的返回值
 */
export function useFormDrawer(options) {
  const { emptyForm, beforeOpen, fetch, create, update, beforeSubmit, toPayload, onSuccess, successMessage = t('common.msg.saveSuccess') } = options

  const open = ref(false)
  const loading = ref(false)
  const formRef = ref()
  const form = ref(emptyForm())
  const writes = useRecordWrites()
  // 同一抽屉内，新建请求共用一个占位。关闭重开后仍要等该次提交完成，编辑其他记录不受影响。
  const saving = computed(() => writes.saving(form.value.id ?? null))
  const snapshot = ref('')

  const isEdit = computed(() => form.value.id != null)
  const dirty = computed(() => open.value && !loading.value && JSON.stringify(form.value) !== snapshot.value)

  const markClean = () => (snapshot.value = JSON.stringify(form.value))
  // 快照置空：表单内容总与之不同，打开期间始终为已修改
  const markPrefilled = () => (snapshot.value = '')

  const latest = useLatest()
  /**
   * 打开抽屉并在 loading 状态下准备表单数据；失败时关闭抽屉（错误提示由请求拦截器统一处理）。
   * 加载中关闭后又打开另一条时，只采用最后一次打开的数据：prepare 返回准备好的表单（没有时用 initial）
   */
  async function show(initial, prepare) {
    // 有些抽屉只转换列表行，等待请求结束也无法使传入的旧行变新。
    if (initial.id != null && writes.saving(initial.id)) {
      message.warning(t('components.formDrawer.editPending'))
      return
    }
    const prefilled = prefilling
    const isCurrent = latest.begin()
    form.value = initial
    open.value = true
    loading.value = true
    try {
      const prepared = await prepare()
      if (!isCurrent()) return
      if (prepared) form.value = prepared
    } catch (e) {
      if (isCurrent()) open.value = false
      throw e
    } finally {
      if (isCurrent()) loading.value = false
    }
    prefilled ? markPrefilled() : markClean()
  }

  function openCreate(defaults = {}) {
    return show({ ...emptyForm(), ...defaults }, async () => {
      await beforeOpen?.(null)
    })
  }

  function openEdit(record) {
    return show({ ...emptyForm(), id: record.id }, async () => {
      const [detail] = await Promise.all([fetch ? fetch(record) : record, beforeOpen?.(record)])
      return { ...emptyForm(), ...omit(detail, READONLY_FIELDS) }
    })
  }

  const submit = () => submitAs()
  async function submitAs(mode) {
    if (!open.value || saving.value || loading.value) return
    const target = form.value
    const id = target.id
    if (beforeSubmit?.(target) === false) return
    try {
      await formRef.value?.validate()
    } catch {
      return // 校验失败，表单项会显示错误信息
    }
    // 校验期间可能已重开抽屉，或新选的来源仍在读取。
    if (!open.value || target !== form.value || id !== target.id || saving.value || loading.value || beforeSubmit?.(target) === false) return
    const payload = toPayload ? toPayload(target) : omit(target, ['id', ...READONLY_FIELDS])
    const result = await writes.track(id ?? null, id != null ? update(id, payload, mode) : create(payload, mode), target)
    // 旧单保存成功仍要刷新列表，但不能关闭新表单、清掉它的保存状态。
    if (target === form.value) {
      message.success(typeof successMessage === 'function' ? successMessage(result) : successMessage)
      open.value = false
    }
    onSuccess?.()
  }

  function close() {
    // 新建共用提交锁，但关闭提示只针对当前表单，不能把新填的内容误报为已发送。
    const pending = writes.saving(form.value.id ?? null, form.value)
    if (!pending && !dirty.value) {
      open.value = false
      return
    }
    const target = form.value
    Modal.confirm({
      title: pending ? t('components.formDrawer.savingTitle') : t('system.role.discardTitle'),
      content: pending ? t('components.formDrawer.savingContent') : t('components.formDrawer.discardContent'),
      okText: pending ? t('common.action.close') : t('common.action.discard'),
      okType: pending ? 'primary' : 'danger',
      cancelText: pending ? t('common.action.cancel') : t('system.role.keepEditing'),
      onOk: () => {
        if (target === form.value) open.value = false
      }
    })
  }

  return { open, loading, saving, formRef, form, isEdit, dirty, openCreate, openEdit, submit, submitAs, close }
}
