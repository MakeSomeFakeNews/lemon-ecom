/** Operations → Analytics → Traffic & Conversion (/ecom/traffic), plus texts for pulling settlement reports and syncing platform inventory */
export default {
  tip: 'Data comes from the Amazon sales and traffic report, with a delay of about 2 days and later restatements. Dates are marketplace local dates. Organic sessions = sessions − ad clicks, an estimate: repeated ad clicks by one visitor within 24 hours count as one session. Ad clicks and system orders cover only dates that have traffic data',
  keywordPh: 'ASIN / platform SKU / title',
  dateRange: 'Date Range',
  selectRange: 'Please select a date range',
  sync: 'Sync Traffic Data',
  syncTip: 'One report task per day, up to 60 days at a time, ending yesterday at the latest. Amazon limits how often reports can be created, so tasks are queued',
  syncCreated: '{n} report tasks created. They are downloaded automatically once generated; check progress in Amazon Reports',
  syncRunning: 'Report tasks for the selected dates are already in progress',
  trend: 'Daily Trend',
  rates: 'Buy box and organic shares',
  measure: {
    sessions: 'Sessions',
    pageViews: 'Page Views',
    units: 'Units Ordered',
    sales: 'Ordered Sales',
    conversion: 'Conversion'
  },
  sort: {
    SESSIONS: 'Sort by sessions',
    PAGE_VIEWS: 'Sort by page views',
    UNITS: 'Sort by units ordered',
    SALES: 'Sort by sales',
    CONVERSION: 'Sort by conversion'
  },
  sessions: 'Sessions',
  pageViews: 'Page Views',
  units: 'Units Ordered',
  sales: 'Ordered Sales',
  conversion: 'Conversion',
  buyBoxPercent: 'Buy Box Share',
  adClicks: 'Ad Clicks',
  adOrders: 'Ad Orders',
  naturalSessions: 'Organic Sessions',
  adSessions: 'Ad Sessions',
  naturalSessionPercent: 'Organic Traffic',
  naturalOrderPercent: 'Organic Orders',
  systemUnits: 'System Order Units',
  systemOrders: '{n} platform orders',
  parentAsin: 'Parent ASIN',
  skuCount: '({n} SKUs)',
  mom: 'vs prev.',
  points: '{n} pts',
  compareRange: 'Compared with {range}',
  missingDays: '{n} days without traffic data',
  missingRates: 'No exchange rate for these currencies, sales not included: {list}',
  settlement: {
    pull: 'Pull from Amazon',
    upload: 'Upload Settlement Report',
    pullTip: 'List settlement reports Amazon generated in the last 90 days and import the missing ones',
    pulled: 'Amazon has {listed} settlement reports, {processed} processed this time. See notes in Amazon Reports',
    pulledPartly: '{processed} processed, {failed} failed: {error}',
    uploadTip: 'The Flat File V2 settlement report downloaded from Seller Central, Payments → Reports Repository'
  },
  stock: {
    sync: 'Sync from Platform',
    created: 'FBA inventory report task created. Inventory is updated once Amazon generates it; check progress in Amazon Reports'
  }
}
