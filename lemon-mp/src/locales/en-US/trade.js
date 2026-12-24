/** Mobile documents (trade.xxx): quick receipt (direct purchase receipt), save modes (draft / save and post), drafts, print / share PDF */
export default {
  entry: {
    purchase: 'Quick Receipt',
    draft: 'Drafts'
  },
  kind: {
    salesOut: 'Sales Delivery',
    purchaseIn: 'Purchase Receipt'
  },
  partner: {
    salesOut: 'Customer',
    purchaseIn: 'Supplier'
  },
  save: {
    save: 'Save',
    draft: 'Save Draft',
    post: 'Save & Post',
    draftSaved: 'Draft saved, pending review',
    posted: 'Posted'
  },
  form: {
    more: 'More details',
    pick: 'Browse',
    pickWarehouse: 'Select warehouse',
    scanPh: 'Barcode, code or name',
    scanLocationPh: 'Product or location',
    goods: 'Products',
    goodsTotal: 'Subtotal',
    count: '{n} items · {qty} pcs',
    discounted: '{amount} off',
    freightN: 'Freight {amount}',
    kindRate: '{name} ({rate}%)',
    pricePh: 'Price',
    unit: 'Entry unit',
    priceFrom: 'Price source',
    autoLocation: 'Location: auto',
    short: 'insufficient stock',
    serialTip: 'Select this line, then scan each serial number',
    serialN: '{n} scanned. Tap a serial number to remove it',
    done: 'Done',
    doneN: 'Done ({n} selected)',
    notFound: 'Nothing found. Try another keyword',
    noHistory: 'No past transactions'
  },
  purchase: {
    disabled: 'Direct documents are disabled (business rule "Allow direct documents"). Receive against a purchase order on the desktop or use Receive.',
    supplier: 'Supplier',
    bizDate: 'Receipt Date',
    emptyRows: 'Scan or search products to start',
    batchRequired: 'Required',
    expiry: 'Expiry',
    payable: 'Payable',
    submit: 'Confirm Receipt',
    selectSupplier: 'Please select a supplier',
    sheet: {
      supplier: 'Select Supplier',
      material: 'Select Product'
    }
  },
  draft: {
    title: 'Draft',
    searchPh: 'Search document no.',
    bizDate: 'Date',
    orderNo: 'Order No.',
    totalAmount: 'Total (estimated)',
    createBy: 'Prepared By',
    docNo: 'Doc. No.',
    reviewing: 'Pending review',
    gone: 'Draft not found. It may have been posted or deleted',
    notFound: 'No matching document no.',
    emptyTip: 'Use Save Draft when creating a document and it will wait here for review',
    postedTip: '{kind} created and posted',
    back: 'Back to drafts',
    items: 'Lines ({n})',
    qtyPrice: '{qty} {unit} × {price}',
    post: 'Post',
    postConfirm: 'Post draft {no}? Stock will move and receivables / payables will be created.',
    deleteConfirm: 'Delete draft {no}?'
  },
  print: {
    ask: 'Print or share this document (PDF)?',
    print: 'Print / Share',
    later: 'Not now',
    generating: 'Generating PDF',
    failed: 'Failed to generate PDF',
    direct: 'Direct',
    pickFormat: 'Choose print format',
    lastUsed: 'last used',
    isDefault: 'default',
    more: 'More formats…',
    formatTagged: '{name} ({tags})'
  }
}
