/** Quick lookup (lookup.xxx): search, price setting, product sheet (stock by location, selling / purchase price history, images), trades, price reference */
export default {
  entry: 'Quick Lookup',
  searchPh: 'Name / spec / initials / barcode',
  voiceHold: 'Hold to talk',
  voiceRelease: 'Release',
  voiceFail: 'Nothing recognized',
  voiceDenied: 'Please allow microphone access',
  colQty: 'Stock',
  colPrice: 'Price',
  noPrice: 'No price',
  priceDenied: 'No permission for this price, showing stock only',
  showPrice: 'Price shown',
  empty: 'No products match "{text}". Try the spec, code or initials',
  emptyAll: 'No products yet. Add them in Materials on the web',
  noStock: 'Out of stock',
  tab: {
    stock: 'Stock',
    sales: 'Selling',
    purchase: 'Purchase',
    image: 'Images'
  },
  setting: {
    title: 'Price to Show',
    tip: 'Choose one price for the search results. Your choice is remembered; grey ones are not permitted',
    purchase: 'Purchase',
    cost: 'Cost',
    sales: 'Sales',
    none: 'Other',
    noPermission: 'No permission',
    saved: 'Saved'
  },
  image: {
    empty: 'No images. Upload them in Materials on the web'
  },
  stock: {
    batch: 'Batch {batch}',
    expiry: 'Expires {date}',
    frozen: 'Frozen {n}',
    total: 'All warehouses',
    excluded: 'Includes {n} in defective or consignment warehouses, which search results leave out',
    empty: 'No stock in any warehouse',
    history: 'Movement history'
  },
  price: {
    recent: 'Last 3 trades',
    latest: 'Latest',
    max: 'Highest',
    min: 'Lowest',
    none: 'No records',
    noSales: 'No sales yet',
    noPurchase: 'No purchases yet',
    noPermission: 'No permission to view this price',
    moreTrades: 'All trades',
    moreContent: 'Price reference (quotes, customers…)',
    scope: 'Based on documents you can see; prices are tax-inclusive before discounts'
  },
  trades: {
    salesTitle: 'Sales Trades',
    purchaseTitle: 'Purchase Trades',
    start: 'Start date',
    end: 'End date',
    keywordPh: 'Partner code, name or phone',
    empty: 'No matching trades',
    qty: 'Qty {n}',
    prepared: 'Prepared {name}',
    reviewed: 'Reviewed {name}'
  },
  ref: {
    title: 'Price Reference',
    keywordPh: 'Partner code or name',
    quotations: 'Quotes',
    sales: 'Sales',
    purchases: 'Purchases',
    customerCompare: 'By customer',
    supplierCompare: 'By supplier',
    noPermission: 'No permission to view price reference',
    empty: 'No matching records',
    last: 'Latest',
    min: 'Lowest',
    max: 'Highest'
  }
}
