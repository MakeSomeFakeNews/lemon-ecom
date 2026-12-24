/** 亚马逊 A+ 页面 */
export default {
  common: { store: '店铺', name: '页面名称', locale: '语言' },
  list: {
    keywordPh: '页面名称 / ASIN',
    local: '本地修改',
    dirty: '未保存到亚马逊',
    type: '内容类型',
    asinCount: 'ASIN 数',
    amzUpdateTime: '亚马逊更新时间',
    submitTime: '提交审核时间',
    syncTime: '最近同步',
    sync: '从亚马逊同步',
    syncTip: '请先选择店铺',
    syncDone: '共 {total} 个页面，新增 {created} 个，更新 {updated} 个，已删除 {removed} 个',
    tip: '编辑先保存在本地，再保存到亚马逊或提交审核。需要品牌备案。审核结果每小时更新一次',
    deleteConfirm: '确定删除该页面？'
  },
  form: {
    add: '新建 A+ 页面',
    edit: '编辑 A+ 页面',
    nameExtra: '只在后台显示，买家看不到',
    asins: '关联的 ASIN',
    asinsExtra: '输入后回车，可粘贴多个。保存到亚马逊时会替换原来的全部关联，去掉的 ASIN 上页面会撤下',
    asinRule: 'ASIN 应为 10 位字母和数字',
    modules: '页面模块（{n} / {max}）',
    addModule: '添加模块',
    deleteModule: '删除该模块？',
    storeFirst: '请先选择店铺',
    saved: '已保存在本地，还没有保存到亚马逊'
  },
  moduleType: {
    STANDARD_HEADER_IMAGE_TEXT: '标准图片标题与文字',
    STANDARD_SINGLE_SIDE_IMAGE: '标准单侧图片',
    STANDARD_THREE_IMAGE_TEXT: '标准三图文',
    STANDARD_FOUR_IMAGE_TEXT: '标准四图文',
    STANDARD_COMPARISON_TABLE: '标准对比表',
    STANDARD_TEXT: '标准文字',
    STANDARD_PRODUCT_DESCRIPTION: '标准商品描述',
    STANDARD_COMPANY_LOGO: '标准公司徽标'
  },
  module: {
    headline: '标题',
    body: '正文，每行一段',
    formatTip: '该正文带有加粗等格式，修改过的段落会失去格式',
    left: '图片在左',
    right: '图片在右',
    highlight: '突出显示',
    productTitle: '商品名称',
    metric: '对比项',
    addMetric: '添加对比项',
    unsupported: '这里不能编辑该类型的模块，保存时内容原样保留',
    raw: '查看原始内容'
  },
  image: {
    alt: '替代文字（必填）',
    remove: '移除图片',
    noPreview: '在其他地方上传的图片，无法预览',
    tooSmall: '图片不能小于 {w} × {h} 像素',
    invalid: '无法读取该图片'
  },
  action: {
    validate: '校验',
    valid: '校验通过',
    push: '保存到亚马逊',
    pushed: '已保存到亚马逊（草稿）',
    submit: '提交审核',
    submitConfirm: '提交亚马逊审核？',
    submitContent: '会先校验，并把本地修改保存到亚马逊。审核通过后自动发布到关联的 ASIN，审核期间不能修改。',
    submitted: '已提交审核',
    suspend: '撤下',
    suspendConfirm: '从全部关联的 ASIN 上撤下该页面？',
    suspended: '已撤下'
  }
}
