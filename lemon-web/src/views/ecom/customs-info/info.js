import { t } from '@/locales'

/** 是 / 否 */
export const flagText = (v) => (v === 1 ? t('ecomCustoms.common.yes') : t('ecomCustoms.common.no'))

/** 导入列，与列表导出的表头相同；空单元格保留原值 */
export const importColumns = [
  { title: t('ecomCustoms.info.materialCode'), key: 'materialCode', required: true },
  { title: t('ecomCustoms.info.nameCn'), key: 'nameCn' },
  { title: t('ecomCustoms.info.nameEn'), key: 'nameEn' },
  { title: t('ecomCustoms.info.hsCode'), key: 'hsCode' },
  { title: t('ecomCustoms.info.declareElements'), key: 'declareElements', width: 40 },
  { title: t('ecomCustoms.info.brandType'), key: 'brandType', dict: 'ecom_customs_brand_type' },
  { title: t('ecomCustoms.info.exportPreference'), key: 'exportPreference', dict: 'ecom_export_preference' },
  { title: t('ecomCustoms.info.originCountry'), key: 'originCountry' },
  { title: t('ecomCustoms.info.declarePrice'), key: 'declarePrice', type: 'number' },
  { title: t('ecomCustoms.info.currency'), key: 'currency' },
  { title: t('ecomCustoms.info.customsUnit'), key: 'customsUnit' },
  { title: t('ecomCustoms.info.unitRatio'), key: 'unitRatio', type: 'number' },
  { title: t('ecomCustoms.info.netWeight'), key: 'netWeight', type: 'number' },
  { title: t('ecomCustoms.info.grossWeight'), key: 'grossWeight', type: 'number' },
  { title: t('ecomCustoms.info.hasBattery'), key: 'hasBattery', type: 'bool' },
  { title: t('ecomCustoms.info.hasMagnet'), key: 'hasMagnet', type: 'bool' },
  { title: t('ecomCustoms.info.refundRate'), key: 'refundRate', type: 'number' },
  { title: t('ecomCustoms.info.destText'), key: 'destText', width: 36 },
  { title: t('ecomCustoms.info.texture'), key: 'texture' },
  { title: t('ecomCustoms.info.purpose'), key: 'purpose' },
  { title: t('common.field.remark'), key: 'remark' }
]

export const importSample = {
  materialCode: 'WL000001',
  nameCn: t('ecomCustoms.info.sampleNameCn'),
  nameEn: 'Phone case',
  hsCode: '3926909090',
  declareElements: t('ecomCustoms.info.sampleElements'),
  brandType: t('ecomCustoms.info.sampleBrand'),
  exportPreference: t('ecomCustoms.info.samplePreference'),
  originCountry: 'CN',
  declarePrice: 1.5,
  currency: 'USD',
  customsUnit: t('ecomCustoms.info.sampleUnit'),
  unitRatio: 1,
  netWeight: 0.05,
  grossWeight: 0.08,
  hasBattery: t('ecomCustoms.common.no'),
  hasMagnet: t('ecomCustoms.common.no'),
  refundRate: 13,
  destText: 'US:3926909985:5.3;DE:39269097:6.5'
}
