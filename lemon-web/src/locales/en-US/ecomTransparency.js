/** 亚马逊透明计划 */
export default {
  common: { store: 'Store', sku: 'Seller SKU', title: 'Title' },
  label: { name: 'Transparency Label' },
  list: {
    add: 'Enroll SKU',
    edit: 'Edit Enrollment',
    keywordPh: 'SKU / ASIN / GTIN / title',
    lowOnly: 'Low stock only',
    lowTip: 'Below the alert level of {n}. Download more codes from the Transparency portal and import them',
    tip: 'Amazon offers no public API for downloading Transparency codes. Download the code file from the Transparency portal, import it here, then allocate and print. Each code belongs to one unit and is never allocated twice',
    available: 'Available',
    used: 'Used',
    voided: 'Void',
    warnQty: 'Alert Level',
    warnExtra: 'Sends a message when fewer codes are available. 0 disables the alert',
    gtinExtra: 'UPC / EAN enrolled in Transparency. When set, imported brand serials are checked against it',
    gtinRule: 'Must have 8 to 14 digits',
    deleteConfirm: 'Delete it? SKUs with imported codes cannot be deleted, only disabled'
  },
  import: {
    title: 'Import Codes',
    titleOf: 'Import Codes - {sku}',
    ok: 'Import',
    tip: 'Supports csv, txt and xlsx. Codes starting with AZ: or ZA:, or GTIN + serial, are detected automatically. Make sure the file belongs to this SKU; Amazon-generated codes cannot be checked against the product',
    drag: 'Click or drop a file here',
    found: '{file}: {n} codes found',
    tooMany: 'Up to {n} codes at a time. Split the file',
    done: '{n} imported, {dup} duplicates skipped, {bad} invalid',
    samples: 'Invalid examples: {list}',
    dupTip: 'Duplicate codes were imported before and are not added again'
  },
  print: {
    action: 'Allocate & Print',
    titleOf: 'Allocate & Print - {sku}',
    ok: 'Allocate & Print',
    qty: 'Quantity',
    rest: '{n} available, up to 2000 at a time',
    remark: 'Purpose',
    remarkPh: 'e.g. purchase order or shipment no.',
    tip: 'Allocated codes are marked as used and never given to other units. If printing fails, reprint the same batch under History'
  },
  batch: {
    title: 'History',
    titleOf: 'Import & Print History - {sku}',
    type: 'Type',
    qty: 'Qty',
    remark: 'File / Purpose',
    printCount: 'Times Printed',
    operator: 'Operator',
    reprint: 'Reprint',
    reprintConfirm: 'This prints the same codes again. Destroy the earlier labels first so that no two units share a code'
  },
  void: {
    title: 'Void Codes',
    tip: 'Void codes of damaged or lost labels. This cannot be undone',
    placeholder: 'Paste or scan codes, one per line, up to 500',
    found: '{n} codes found',
    done: '{n} codes voided'
  }
}
