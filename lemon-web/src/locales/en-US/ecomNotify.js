/** 亚马逊消息通知 */
export default {
  common: { store: 'Store', type: 'Notification Type', result: 'Received {received}, processed {done}, failed {failed}, deferred {waiting}' },
  tab: { channel: 'Queues & Subscriptions', log: 'Notification Log' },
  channel: {
    add: 'Add Queue',
    edit: 'Edit Queue',
    tip: 'Amazon pushes order, offer, report and stock changes to your own SQS queue, which is read every minute. Marketplaces of the same seller account only need one queue',
    guide: 'Create a standard queue in AWS and allow the Amazon principal 437568002678 to call sqs:SendMessage and sqs:GetQueueAttributes in its access policy. Then create an access key limited to receiving, deleting and reading attributes on that queue',
    queueArn: 'SQS Queue ARN',
    arnRule: 'Expected arn:aws:sqs:region:account:queue-name. FIFO queues are not supported',
    region: 'Region',
    regionExtra: 'Defaults to the region in the ARN',
    keys: 'Access Key',
    keySaved: 'Set',
    keyMissing: 'Not Set',
    accessKeyId: 'Access Key ID',
    secretAccessKey: 'Secret Access Key',
    keyExtra: 'Stored encrypted and never shown again',
    keep: 'Already set, leave blank to keep',
    endpointUrl: 'Custom Endpoint',
    endpointExtra: 'Only needed for VPC endpoints and similar setups',
    subscriptions: 'Subscriptions',
    subCount: '{n} types',
    lastPollTime: 'Last Received At',
    lastReceived: 'Messages Received',
    test: 'Test Connection',
    testOk: 'Connected. About {n} messages in the queue',
    poll: 'Receive Now',
    deleteConfirm: 'Notifications of this store will no longer be received. Delete the queue?'
  },
  sub: {
    title: 'Subscriptions - {name}',
    tip: 'Subscriptions belong to the seller account and cover all of its marketplaces',
    refresh: 'Refresh from Amazon',
    on: 'Subscribed',
    off: 'Not Subscribed',
    subscribe: 'Subscribe',
    unsubscribe: 'Unsubscribe',
    unsubscribeConfirm: 'Amazon will stop sending this notification. Unsubscribe?',
    eventBridge: 'Amazon only delivers this type to EventBridge. After subscribing, associate the partner event source in AWS EventBridge and add a rule that forwards events to this queue'
  },
  typeDesc: {
    ORDER_CHANGE: 'Runs an incremental order sync; changes of a store are merged, at least 3 minutes apart',
    ANY_OFFER_CHANGED: 'Updates competitor prices and alerts when a new seller joins (at most one per 5 minutes)',
    REPORT_PROCESSING_FINISHED: 'Downloads a report as soon as it is ready',
    FEED_PROCESSING_FINISHED: 'Retrieves the result of uploads such as VAT invoices as soon as they are processed',
    FBA_INVENTORY_AVAILABILITY_CHANGES: 'Updates platform stock and FBA inventory health quantities',
    LISTINGS_ITEM_STATUS_CHANGE: 'Updates whether a listing is active or inactive',
    FULFILLMENT_ORDER_STATUS: 'Syncs a multi-channel fulfillment order as soon as its status changes'
  },
  log: {
    receiveTime: 'Received At',
    eventTime: 'Event Time',
    bizKey: 'Subject',
    keywordPh: 'Order no. / ASIN / SKU / report ID / notification ID',
    message: 'Result',
    attempts: 'Failures',
    nextTime: 'Next Attempt',
    notificationId: 'Notification ID',
    payload: 'Payload',
    retry: 'Reprocess'
  }
}
