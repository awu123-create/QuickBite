import type { Locale } from '@/shared/i18n'

export interface ProfileLabels {
  title: string
  loading: string
  profileTitle: string
  fullName: string
  fullNamePlaceholder: string
  phone: string
  phonePlaceholder: string
  email: string
  role: string
  roleCustomer: string
  roleMerchant: string
  roleCourier: string
  saveProfile: string
  savingProfile: string
  profileSaved: string
  profileSaveFailed: string
  phoneConflict: string
  loadFailedTitle: string
  loadFailedDescription: string
  retry: string
  signInTitle: string
  signInDescription: string
  signIn: string
  addressesTitle: string
  addressForbidden: string
  addAddress: string
  newAddressTitle: string
  editAddressTitle: string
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
  defaultAddress: string
  defaultBadge: string
  saveAddress: string
  savingAddress: string
  addressSaved: string
  addressSaveFailed: string
  addressDeleted: string
  addressDeleteFailed: string
  loadAddressesFailed: string
  noAddresses: string
  setDefault: string
  edit: string
  delete: string
  deleteConfirm: string
  cancel: string
  editUnavailable: string
}

export const profileLabels: Record<Locale, ProfileLabels> = {
  en: {
    title: 'Profile',
    loading: 'Loading...',
    profileTitle: 'Basic information',
    fullName: 'Full name',
    fullNamePlaceholder: 'e.g. Alex Morgan',
    phone: 'Phone number',
    phonePlaceholder: '+86 138 0000 0000',
    email: 'Email',
    role: 'Account role',
    roleCustomer: 'Customer',
    roleMerchant: 'Merchant',
    roleCourier: 'Courier',
    saveProfile: 'Save changes',
    savingProfile: 'Saving...',
    profileSaved: 'Profile updated.',
    profileSaveFailed: 'Could not save the profile. Check the fields and try again.',
    phoneConflict: 'That phone number is already registered to another account.',
    loadFailedTitle: 'Profile unavailable',
    loadFailedDescription: 'The profile could not be loaded. Check the connection and try again.',
    retry: 'Try again',
    signInTitle: 'Sign in to manage your profile',
    signInDescription: 'Your profile and address book are only available to signed-in accounts.',
    signIn: 'Sign in',
    addressesTitle: 'Addresses',
    addressForbidden: 'The address book is available to customer accounts.',
    addAddress: 'Add address',
    newAddressTitle: 'New delivery address',
    editAddressTitle: 'Edit delivery address',
    label: 'Label',
    labelPlaceholder: 'Home, Office, Dorm...',
    recipientName: 'Recipient name',
    recipientNamePlaceholder: 'Who should receive the order?',
    recipientPhone: 'Recipient phone',
    recipientPhonePlaceholder: 'Contact number at delivery',
    city: 'City',
    cityPlaceholder: 'Shanghai',
    addressLine: 'Street address',
    addressLinePlaceholder: 'Building, street, apartment and room',
    defaultAddress: 'Set as default address',
    defaultBadge: 'Default',
    saveAddress: 'Save address',
    savingAddress: 'Saving...',
    addressSaved: 'Address saved.',
    addressSaveFailed: 'Could not save the address. Check the fields and try again.',
    addressDeleted: 'Address deleted.',
    addressDeleteFailed: 'Could not delete the address. Try again.',
    loadAddressesFailed:
      'The address book could not be loaded. Check the connection and try again.',
    noAddresses: 'No addresses yet',
    setDefault: 'Set default',
    edit: 'Edit',
    delete: 'Delete',
    deleteConfirm: 'Confirm delete',
    cancel: 'Cancel',
    editUnavailable: 'Editing addresses is not available for this account.',
  },
  zh: {
    title: '个人资料',
    loading: '加载中...',
    profileTitle: '基本信息',
    fullName: '姓名',
    fullNamePlaceholder: '例如：Alex Morgan',
    phone: '手机号',
    phonePlaceholder: '+86 138 0000 0000',
    email: '邮箱',
    role: '账户角色',
    roleCustomer: '顾客',
    roleMerchant: '商家',
    roleCourier: '骑手',
    saveProfile: '保存修改',
    savingProfile: '保存中...',
    profileSaved: '个人资料已更新。',
    profileSaveFailed: '保存失败，请检查填写内容后重试。',
    phoneConflict: '该手机号已被其他账户注册。',
    loadFailedTitle: '无法加载个人资料',
    loadFailedDescription: '请检查网络连接后重试。',
    retry: '重试',
    signInTitle: '登录后管理个人资料',
    signInDescription: '个人资料和地址簿仅对已登录账户开放。',
    signIn: '登录',
    addressesTitle: '地址',
    addressForbidden: '地址簿仅对顾客账户开放。',
    addAddress: '新增地址',
    newAddressTitle: '新增收货地址',
    editAddressTitle: '编辑收货地址',
    label: '标签',
    labelPlaceholder: '家、公司、宿舍...',
    recipientName: '收件人',
    recipientNamePlaceholder: '谁接收这份订单？',
    recipientPhone: '收件人电话',
    recipientPhonePlaceholder: '配送时联系号码',
    city: '城市',
    cityPlaceholder: '上海',
    addressLine: '详细地址',
    addressLinePlaceholder: '楼栋、街道、门牌号、房间号',
    defaultAddress: '设为默认地址',
    defaultBadge: '默认',
    saveAddress: '保存地址',
    savingAddress: '保存中...',
    addressSaved: '地址已保存。',
    addressSaveFailed: '保存失败，请检查填写内容后重试。',
    addressDeleted: '地址已删除。',
    addressDeleteFailed: '删除失败，请重试。',
    loadAddressesFailed: '无法加载地址簿，请检查网络连接后重试。',
    noAddresses: '暂无地址',
    setDefault: '设为默认',
    edit: '编辑',
    delete: '删除',
    deleteConfirm: '确认删除',
    cancel: '取消',
    editUnavailable: '当前账户暂不支持编辑地址。',
  },
}
