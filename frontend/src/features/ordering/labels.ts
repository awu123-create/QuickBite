import type { Locale } from '@/shared/i18n'

export interface OrderingLabels {
  common: {
    loading: string
    retry: string
    signIn: string
    signInTitle: string
    signInDescription: string
    forbiddenTitle: string
    forbiddenDescription: string
    loadFailedTitle: string
    loadFailedDescription: string
    cartChanged: string
    storeClosed: string
    itemUnavailable: string
    invalidCoordinates: string
  }
  search: {
    eyebrow: string
    title: string
    subtitle: string
    city: string
    cityPlaceholder: string
    keyword: string
    keywordPlaceholder: string
    search: string
    clear: string
    results: string
    open: string
    closed: string
    viewMenu: string
    matchingDishes: string
    emptyTitle: string
    emptyDescription: string
    filterHint: string
  }
  store: {
    eyebrow: string
    menuTitle: string
    menuDescription: string
    backToStores: string
    categoriesEmpty: string
    soldOut: string
    add: string
    adding: string
    remove: string
    decrease: string
    increase: string
    cartTitle: string
    cartDescription: string
    cartEmptyTitle: string
    cartEmptyDescription: string
    subtotal: string
    totalItems: string
    checkout: string
    closedNotice: string
    unavailableNotice: string
    signInCart: string
    viewOrders: string
  }
  checkout: {
    eyebrow: string
    title: string
    subtitle: string
    backToMenu: string
    addressTitle: string
    addressDescription: string
    noAddress: string
    addAddress: string
    newAddressTitle: string
    label: string
    labelPlaceholder: string
    recipientName: string
    recipientNamePlaceholder: string
    recipientPhone: string
    recipientPhonePlaceholder: string
    city: string
    cityPlaceholder: string
    addressLine: string
    addressLinePlaceholder: string
    latitude: string
    longitude: string
    saveAddress: string
    savingAddress: string
    defaultBadge: string
    setDefault: string
    deleteAddress: string
    summaryTitle: string
    summaryDescription: string
    orderNote: string
    orderNotePlaceholder: string
    subtotal: string
    delivery: string
    deliveryFree: string
    total: string
    submit: string
    submitting: string
    emptyCart: string
    chooseAddress: string
    createFailed: string
  }
  payment: {
    eyebrow: string
    title: string
    subtitle: string
    backToOrders: string
    order: string
    store: string
    amount: string
    items: string
    paymentTitle: string
    card: string
    cardDescription: string
    wallet: string
    walletDescription: string
    cash: string
    cashDescription: string
    pay: string
    paying: string
    payFailed: string
    notPendingTitle: string
    notPendingDescription: string
    viewTracking: string
  }
}

export const orderingLabels: Record<Locale, OrderingLabels> = {
  en: {
    common: {
      loading: 'Loading...',
      retry: 'Try again',
      signIn: 'Sign in',
      signInTitle: 'Customer sign-in required',
      signInDescription: 'Sign in with the customer account to continue.',
      forbiddenTitle: 'Customer access required',
      forbiddenDescription: 'This ordering flow is available to customer accounts only.',
      loadFailedTitle: 'Data could not be loaded',
      loadFailedDescription: 'Check the service connection, then try again.',
      cartChanged: 'The cart or order changed. The latest state has been refreshed.',
      storeClosed: 'This store is currently closed.',
      itemUnavailable: 'This item is no longer available.',
      invalidCoordinates: 'Enter a latitude from -90 to 90 and a longitude from -180 to 180.',
    },
    search: {
      eyebrow: 'Order from QuickBite',
      title: 'Find your next meal',
      subtitle: 'Search by city and keyword, then open a store to build your cart.',
      city: 'City',
      cityPlaceholder: 'Shanghai',
      keyword: 'Store or dish',
      keywordPlaceholder: 'Rice, noodles, coffee...',
      search: 'Search',
      clear: 'Clear',
      results: 'Stores',
      open: 'Open',
      closed: 'Closed',
      viewMenu: 'View menu',
      matchingDishes: 'Matching dishes',
      emptyTitle: 'No stores found',
      emptyDescription: 'Try another city or a shorter keyword.',
      filterHint: 'Leave both fields empty to browse all open and closed stores.',
    },
    store: {
      eyebrow: 'Store menu',
      menuTitle: 'Menu',
      menuDescription: 'Choose available dishes and manage this store cart.',
      backToStores: 'Back to stores',
      categoriesEmpty: 'No menu items are configured for this store.',
      soldOut: 'Sold out',
      add: 'Add',
      adding: 'Adding',
      remove: 'Remove',
      decrease: 'Decrease quantity',
      increase: 'Increase quantity',
      cartTitle: 'Your cart',
      cartDescription: 'Only items belonging to this store are shown here.',
      cartEmptyTitle: 'Cart is empty',
      cartEmptyDescription: 'Add dishes from the menu to start an order.',
      subtotal: 'Subtotal',
      totalItems: 'items',
      checkout: 'Continue to checkout',
      closedNotice: 'This store is closed. Checkout is unavailable.',
      unavailableNotice: 'Remove unavailable items before checkout.',
      signInCart: 'Sign in to add dishes and check out.',
      viewOrders: 'View my orders',
    },
    checkout: {
      eyebrow: 'Order confirmation',
      title: 'Confirm your order',
      subtitle: 'Choose a delivery address, review the cart and lock the order for payment.',
      backToMenu: 'Back to menu',
      addressTitle: 'Delivery address',
      addressDescription: 'Choose where this order should be delivered.',
      noAddress: 'No saved addresses. Add one to continue.',
      addAddress: 'Add address',
      newAddressTitle: 'New address',
      label: 'Label',
      labelPlaceholder: 'Home, Work...',
      recipientName: 'Recipient',
      recipientNamePlaceholder: 'Recipient name',
      recipientPhone: 'Phone',
      recipientPhonePlaceholder: 'Contact phone',
      city: 'City',
      cityPlaceholder: 'Shanghai',
      addressLine: 'Street address',
      addressLinePlaceholder: 'Street, building, room',
      latitude: 'Latitude',
      longitude: 'Longitude',
      saveAddress: 'Save address',
      savingAddress: 'Saving',
      defaultBadge: 'Default',
      setDefault: 'Set default',
      deleteAddress: 'Delete',
      summaryTitle: 'Order summary',
      summaryDescription: 'Prices are locked when you submit the order.',
      orderNote: 'Order note',
      orderNotePlaceholder: 'Optional note for the store',
      subtotal: 'Subtotal',
      delivery: 'Delivery',
      deliveryFree: 'Free',
      total: 'Total',
      submit: 'Lock order and continue to payment',
      submitting: 'Locking order',
      emptyCart: 'This store cart is empty. Return to the menu and add dishes.',
      chooseAddress: 'Choose a delivery address before continuing.',
      createFailed: 'The order could not be locked. Review the cart and try again.',
    },
    payment: {
      eyebrow: 'Cashier',
      title: 'Complete payment',
      subtitle: 'Choose a payment method to move this order to the store workbench.',
      backToOrders: 'Back to orders',
      order: 'Order',
      store: 'Store',
      amount: 'Amount due',
      items: 'Items',
      paymentTitle: 'Payment method',
      card: 'Card',
      cardDescription: 'Simulated bank card payment',
      wallet: 'Wallet',
      walletDescription: 'Simulated QuickBite wallet payment',
      cash: 'Cash',
      cashDescription: 'Pay cash on delivery',
      pay: 'Pay now',
      paying: 'Paying',
      payFailed: 'Payment could not be completed. Refresh and try again.',
      notPendingTitle: 'This order is no longer awaiting payment',
      notPendingDescription: 'Return to orders to view the latest status.',
      viewTracking: 'Track order',
    },
  },
  zh: {
    common: {
      loading: '正在加载...',
      retry: '重试',
      signIn: '去登录',
      signInTitle: '请先登录顾客账号',
      signInDescription: '请使用顾客账号登录后继续。',
      forbiddenTitle: '需要顾客账号权限',
      forbiddenDescription: '点餐流程仅对顾客账号开放。',
      loadFailedTitle: '数据加载失败',
      loadFailedDescription: '请检查服务连接后重试。',
      cartChanged: '购物车或订单已变化，已刷新最新状态。',
      storeClosed: '该门店当前已打烊。',
      itemUnavailable: '该菜品当前不可售。',
      invalidCoordinates: '纬度必须在 -90 至 90，经度必须在 -180 至 180。',
    },
    search: {
      eyebrow: 'QuickBite 点餐',
      title: '今天想吃什么',
      subtitle: '按城市和关键词搜店搜菜，进入门店后选择菜品并加入购物车。',
      city: '城市',
      cityPlaceholder: '上海',
      keyword: '门店或菜品',
      keywordPlaceholder: '米饭、面条、咖啡...',
      search: '搜索',
      clear: '清空',
      results: '门店',
      open: '营业中',
      closed: '已打烊',
      viewMenu: '查看菜单',
      matchingDishes: '匹配菜品',
      emptyTitle: '没有找到门店',
      emptyDescription: '请更换城市或缩短关键词后重试。',
      filterHint: '城市和关键词都留空时显示全部门店。',
    },
    store: {
      eyebrow: '门店菜单',
      menuTitle: '菜单',
      menuDescription: '选择可售菜品，并管理当前门店的购物车。',
      backToStores: '返回搜店',
      categoriesEmpty: '该门店还没有配置菜品。',
      soldOut: '已售罄',
      add: '加入购物车',
      adding: '加入中',
      remove: '移除',
      decrease: '减少数量',
      increase: '增加数量',
      cartTitle: '购物车',
      cartDescription: '这里只显示属于当前门店的购物车项。',
      cartEmptyTitle: '购物车为空',
      cartEmptyDescription: '从左侧菜单加入菜品后开始点单。',
      subtotal: '小计',
      totalItems: '件',
      checkout: '去确认订单',
      closedNotice: '门店已打烊，无法继续结算。',
      unavailableNotice: '结算前请移除不可售菜品。',
      signInCart: '登录后即可加入购物车并结算。',
      viewOrders: '查看我的订单',
    },
    checkout: {
      eyebrow: '确认订单',
      title: '核对并锁定订单',
      subtitle: '选择收货地址、核对购物车并锁定待付款订单。',
      backToMenu: '返回菜单',
      addressTitle: '收货地址',
      addressDescription: '选择本次订单的配送地址。',
      noAddress: '还没有收货地址，请先新增一条。',
      addAddress: '新增地址',
      newAddressTitle: '新增收货地址',
      label: '地址标签',
      labelPlaceholder: '家、公司...',
      recipientName: '收货人',
      recipientNamePlaceholder: '收货人姓名',
      recipientPhone: '联系电话',
      recipientPhonePlaceholder: '收货人电话',
      city: '城市',
      cityPlaceholder: '上海',
      addressLine: '详细地址',
      addressLinePlaceholder: '街道、楼栋、门牌号',
      latitude: '纬度',
      longitude: '经度',
      saveAddress: '保存地址',
      savingAddress: '保存中',
      defaultBadge: '默认',
      setDefault: '设为默认',
      deleteAddress: '删除',
      summaryTitle: '订单摘要',
      summaryDescription: '提交锁单时会固定菜品名称、单价和收货地址快照。',
      orderNote: '订单备注',
      orderNotePlaceholder: '可选，填写给门店的备注',
      subtotal: '商品小计',
      delivery: '配送费',
      deliveryFree: '免配送费',
      total: '应付合计',
      submit: '锁定订单并去付款',
      submitting: '正在锁单',
      emptyCart: '当前门店购物车为空，请返回菜单添加菜品。',
      chooseAddress: '请先选择收货地址。',
      createFailed: '锁单失败，请核对购物车后重试。',
    },
    payment: {
      eyebrow: '模拟收银台',
      title: '完成付款',
      subtitle: '选择支付方式，付款后订单会立即进入商家工作台。',
      backToOrders: '返回订单',
      order: '订单',
      store: '门店',
      amount: '应付金额',
      items: '菜品明细',
      paymentTitle: '支付方式',
      card: '银行卡',
      cardDescription: '模拟银行卡支付',
      wallet: '钱包',
      walletDescription: '模拟 QuickBite 钱包支付',
      cash: '现金',
      cashDescription: '货到付款',
      pay: '立即付款',
      paying: '付款中',
      payFailed: '付款未完成，请刷新后重试。',
      notPendingTitle: '该订单已不在待付款状态',
      notPendingDescription: '请返回订单列表查看最新状态。',
      viewTracking: '查看订单追踪',
    },
  },
}
