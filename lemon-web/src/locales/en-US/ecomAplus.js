/** 亚马逊 A+ 页面 */
export default {
  common: { store: 'Store', name: 'Content Name', locale: 'Language' },
  list: {
    keywordPh: 'Content name / ASIN',
    local: 'Local Changes',
    dirty: 'Not Saved to Amazon',
    type: 'Content Type',
    asinCount: 'ASINs',
    amzUpdateTime: 'Updated on Amazon',
    submitTime: 'Submitted At',
    syncTime: 'Last Synced',
    sync: 'Sync from Amazon',
    syncTip: 'Select a store first',
    syncDone: '{total} contents: {created} added, {updated} updated, {removed} removed',
    tip: 'Edits are kept locally until saved to Amazon or submitted. Brand registry is required. Review results are updated hourly',
    deleteConfirm: 'Delete this content?'
  },
  form: {
    add: 'New A+ Content',
    edit: 'Edit A+ Content',
    nameExtra: 'Internal only, not visible to buyers',
    asins: 'Linked ASINs',
    asinsExtra: 'Press Enter after each one, or paste several. Saving to Amazon replaces all links; the content is taken down from removed ASINs',
    asinRule: 'An ASIN must have 10 letters and digits',
    modules: 'Modules ({n} / {max})',
    addModule: 'Add Module',
    deleteModule: 'Delete this module?',
    storeFirst: 'Select a store first',
    saved: 'Saved locally, not yet saved to Amazon'
  },
  moduleType: {
    STANDARD_HEADER_IMAGE_TEXT: 'Standard Image Header With Text',
    STANDARD_SINGLE_SIDE_IMAGE: 'Standard Single Side Image',
    STANDARD_THREE_IMAGE_TEXT: 'Standard Three Images & Text',
    STANDARD_FOUR_IMAGE_TEXT: 'Standard Four Images & Text',
    STANDARD_COMPARISON_TABLE: 'Standard Comparison Chart',
    STANDARD_TEXT: 'Standard Text',
    STANDARD_PRODUCT_DESCRIPTION: 'Standard Product Description',
    STANDARD_COMPANY_LOGO: 'Standard Company Logo'
  },
  module: {
    headline: 'Headline',
    body: 'Body text, one paragraph per line',
    formatTip: 'This text has formatting such as bold. Edited paragraphs lose it',
    left: 'Image Left',
    right: 'Image Right',
    highlight: 'Highlight',
    productTitle: 'Product Title',
    metric: 'Metric',
    addMetric: 'Add Metric',
    unsupported: 'This module type cannot be edited here. Its content is kept as is',
    raw: 'View raw content'
  },
  image: {
    alt: 'Alt text (required)',
    remove: 'Remove Image',
    noPreview: 'Uploaded elsewhere, no preview',
    tooSmall: 'The image must be at least {w} × {h} pixels',
    invalid: 'The image cannot be read'
  },
  action: {
    validate: 'Validate',
    valid: 'Validation passed',
    push: 'Save to Amazon',
    pushed: 'Saved to Amazon as a draft',
    submit: 'Submit for Review',
    submitConfirm: 'Submit to Amazon for review?',
    submitContent: 'The content is validated and local changes are saved to Amazon first. Once approved it is published to the linked ASINs. It cannot be edited during review.',
    submitted: 'Submitted for review',
    suspend: 'Take Down',
    suspendConfirm: 'Take this content down from all linked ASINs?',
    suspended: 'Taken down'
  }
}
