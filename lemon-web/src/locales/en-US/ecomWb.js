/** E-commerce → Wildberries: FBS supplies, sales report pull (backend /ecom/wb) */
export default {
  supply: {
    store: 'Wildberries Store',
    pickStore: 'Select a Wildberries store first',
    empty: 'No open or recently delivered supplies',
    tip: 'Orders join an open supply when shipped. Print stickers, pack, then deliver the supply here and print its QR code',
    no: 'Supply No.',
    name: 'Name',
    open: 'In Assembly',
    delivered: 'Delivered',
    cargoType: 'Cargo Type',
    cargo: { 1: 'Small-sized', 2: 'Oversized', 3: 'Large' },
    crossBorder: 'Cross-Border',
    createdTime: 'Created',
    closedTime: 'Delivered At',
    scanTime: 'Scanned At',
    rejectReason: 'Rejection Reason',
    stickers: 'Stickers',
    barcode: 'QR Code',
    deliver: 'Deliver',
    deliverTitle: 'Deliver supply {no}?',
    deliverContent: 'No orders can be added after delivery, and all orders in the supply move to "In delivery"',
    deliverDone: 'Supply delivered. Print its QR code',
    orders: 'Supply Orders',
    taskId: 'Assembly Order',
    orderNo: 'Platform Order No.',
    sku: 'Seller SKU',
    problem: 'Label Identifier Issue',
    problems: '{n} orders have missing or rejected label identifiers. Complete them in the Wildberries seller portal before delivery',
    notLocal: '(not in this system)'
  },
  settlement: {
    platformPull: 'Pull from Platform',
    pull: 'Pull from Wildberries',
    pullTip: 'Import weekly Wildberries sales reports from the last 90 days that are not imported yet. Wildberries allows one report per minute, so each pull handles up to 2 and may take a few minutes',
    pulled: 'Imported {processed} sales reports',
    remaining: 'Imported {processed}; {remaining} left. Pull again later or wait for the scheduled job',
    none: 'No new sales reports',
    failed: 'Imported {processed}, failed {failed}: {error}'
  }
}
