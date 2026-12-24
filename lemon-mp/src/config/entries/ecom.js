/** 工作台入口（见 index.js）：跨境电商，权限与 Web 端对应页面一致 */
export default [
  { key: 'ecom-data', group: 'ecom', title: 'ecom.entry.data', icon: 'chart-no-axes-combined', url: '/pkg-ecom/data/index', perm: 'ecom:dashboard:list', links: ['/ecom/dashboard', '/dashboard'] },
  { key: 'ecom-order', group: 'ecom', title: 'ecom.entry.order', icon: 'shopping-bag', url: '/pkg-ecom/order/index', perm: 'ecom:order:list', links: ['/ecom/order'] },
  { key: 'ecom-scan-ship', group: 'ecom', title: 'ecom.entry.scanShip', icon: 'scan-barcode', url: '/pkg-ecom/scan-ship/index', perm: 'ecom:package:ship', links: ['/ecom/scan-ship'] },
  { key: 'ecom-inbound', group: 'ecom', title: 'ecom.entry.inbound', icon: 'ship', url: '/pkg-ecom/inbound/index', perm: 'ecom:inbound:list', links: ['/ecom/inbound'] },
  { key: 'ecom-return', group: 'ecom', title: 'ecom.entry.return', icon: 'undo-2', url: '/pkg-ecom/return/index', perm: 'ecom:return:list', links: ['/ecom/return'] }
]
