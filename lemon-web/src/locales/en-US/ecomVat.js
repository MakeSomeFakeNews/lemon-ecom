/** VAT 发票 */
export default {
  tab: { pending: 'Orders to Invoice', invoice: 'Invoices', profile: 'Seller VAT Numbers' },
  common: {
    store: 'Store',
    marketplace: 'Marketplace',
    orderNo: 'Platform Order No.',
    buyer: 'Buyer',
    currency: 'Currency',
    vatRate: 'VAT Rate',
    vatNo: 'VAT No.',
    net: 'Net',
    vat: 'VAT',
    gross: 'Gross'
  },
  pending: {
    keywordPh: 'Order no. / buyer',
    orderDate: 'Order Date',
    country: 'Ship-to Country',
    refund: 'Refunded',
    profile: 'Seller VAT No.',
    profileSet: 'Set',
    profileMissing: 'Missing',
    generate: 'Issue Invoice',
    tip: 'Shipped orders whose VAT / GST is declared by the seller. When the platform collects the tax it also issues the invoice, so those orders are not listed',
    confirmTitle: 'Issue invoices for {n} orders',
    confirmContent: 'Invoice numbers are consecutive. Issued invoices cannot be changed or deleted; use credit notes for refunds.',
    uploadToo: 'Also upload invoices of Amazon EU orders'
  },
  invoice: {
    no: 'Invoice No.',
    type: 'Type',
    date: 'Invoice Date',
    origin: 'Credits {no}',
    credited: 'Credited',
    keywordPh: 'Invoice no. / order no. / buyer',
    upload: 'Upload to Amazon',
    uploadStatus: 'Upload Status',
    uploadTime: 'Submitted At',
    tip: 'Only Amazon EU stores support uploads. A batch is submitted and checked every 2 minutes; failed ones can be uploaded again after checking the reason'
  },
  credit: {
    title: 'Credit Note',
    titleOf: 'Issue Credit Note - {no}',
    return: 'Return',
    amount: 'Gross Amount ({currency})',
    rest: 'Up to {n} can be credited',
    reason: 'Reason',
    reasonExtra: 'Printed on the credit note. Use a language the buyer understands',
    transactionId: 'Amazon Transaction ID',
    transactionExtra: 'Required for uploads. See the transaction-id column of the VAT Invoice Data Report',
    done: 'Credit note issued'
  },
  profile: {
    add: 'Add VAT Number',
    edit: 'Edit VAT Number',
    allStores: 'All stores',
    storeExtra: 'Add a separate record for a store that sells under another legal entity',
    legalName: 'Legal Name',
    address: 'Address',
    invoicePrefix: 'Invoice Prefix',
    invoiceSeq: 'Last Invoice Sequence',
    creditPrefix: 'Credit Note Prefix',
    creditSeq: 'Last Credit Note Sequence',
    seqTip: 'Invoice no. = prefix + 6-digit sequence, continuing from the last used number. The sequence can only be increased',
    nextInvoice: 'Next Invoice No.',
    nextCredit: 'Next Credit Note No.',
    note: 'Invoice Footer',
    prefixRule: 'Up to 16 letters, digits, slashes, hyphens and underscores',
    vatNoRule: '4 to 20 letters and digits without spaces',
    deleteConfirm: 'Delete these VAT details? Issued invoices are not affected'
  },
  result: {
    generated: '{n} invoices issued',
    queued: '{n} invoices queued for upload',
    partial: '{ok} succeeded, {fail} failed',
    generateFail: 'Some orders were not invoiced',
    uploadFail: 'Some invoices cannot be uploaded'
  }
}
