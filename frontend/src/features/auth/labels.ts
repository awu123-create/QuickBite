import type { Locale } from '@/shared/i18n'

export interface AuthLabels {
  title: string
  subtitle: string
  signInTab: string
  registerTab: string
  phone: string
  phoneIdentityHint: string
  email: string
  optional: string
  password: string
  fullName: string
  role: string
  roleCustomer: string
  roleMerchant: string
  roleCourier: string
  storeDetails: string
  vehicle: string
  vehicleBicycle: string
  vehicleEbike: string
  vehicleMotorcycle: string
  storeName: string
  storeCity: string
  storeAddress: string
  storeLatitude: string
  storeLongitude: string
  storePhone: string
  storeOpeningHours: string
  storeCuisineType: string
  storeDescription: string
  showPassword: string
  hidePassword: string
  signingIn: string
  signIn: string
  createAccount: string
  creatingAccount: string
  loginInvalid: string
  loginFailed: string
  registrationConflict: string
  registrationFailed: string
  registrationSuccess: string
  phonePlaceholder: string
  emailPlaceholder: string
  namePlaceholder: string
  passwordHint: string
}

export const authLabels: Record<Locale, AuthLabels> = {
  en: {
    title: 'Sign in to QuickBite',
    subtitle: 'Use your account to enter the operations workspace for your role.',
    signInTab: 'Sign in',
    registerTab: 'Create account',
    phone: 'Phone number',
    phoneIdentityHint: 'Required. This number is your unique sign-in identifier.',
    email: 'Email',
    optional: 'Optional',
    password: 'Password',
    fullName: 'Full name',
    role: 'Account role',
    roleCustomer: 'Customer',
    roleMerchant: 'Merchant',
    roleCourier: 'Courier',
    storeDetails: 'Initial store',
    vehicle: 'Delivery vehicle',
    vehicleBicycle: 'Bicycle',
    vehicleEbike: 'E-bike',
    vehicleMotorcycle: 'Motorcycle',
    storeName: 'Store name',
    storeCity: 'Store city',
    storeAddress: 'Store address',
    storeLatitude: 'Store latitude',
    storeLongitude: 'Store longitude',
    storePhone: 'Store phone',
    storeOpeningHours: 'Opening hours',
    storeCuisineType: 'Cuisine type',
    storeDescription: 'Store description',
    showPassword: 'Show password',
    hidePassword: 'Hide password',
    signingIn: 'Signing in...',
    signIn: 'Sign in',
    createAccount: 'Create account',
    creatingAccount: 'Creating account...',
    loginInvalid: 'The phone number or password is incorrect.',
    loginFailed: 'Sign-in failed. Check the connection and try again.',
    registrationConflict: 'This phone number is already registered.',
    registrationFailed: 'Registration failed. Check the form and try again.',
    registrationSuccess: 'Account created.',
    phonePlaceholder: '+86 138 0000 0000',
    emailPlaceholder: 'name@example.com',
    namePlaceholder: 'Your full name',
    passwordHint: 'Use 8 to 72 characters.',
  },
  zh: {
    title: '登录 QuickBite',
    subtitle: '使用账号进入对应角色的运营工作台。',
    signInTab: '登录',
    registerTab: '创建账号',
    phone: '手机号',
    phoneIdentityHint: '必填。手机号是唯一登录标识，不能与其他账号重复。',
    email: '邮箱',
    optional: '选填',
    password: '密码',
    fullName: '姓名',
    role: '账号角色',
    roleCustomer: '顾客',
    roleMerchant: '商家',
    roleCourier: '骑手',
    storeDetails: '首店信息',
    vehicle: '配送车型',
    vehicleBicycle: '自行车',
    vehicleEbike: '电动车',
    vehicleMotorcycle: '摩托车',
    storeName: '门店名称',
    storeCity: '门店城市',
    storeAddress: '门店地址',
    storeLatitude: '门店纬度',
    storeLongitude: '门店经度',
    storePhone: '门店电话',
    storeOpeningHours: '营业时间',
    storeCuisineType: '菜系类型',
    storeDescription: '门店简介',
    showPassword: '显示密码',
    hidePassword: '隐藏密码',
    signingIn: '正在登录...',
    signIn: '登录',
    createAccount: '创建账号',
    creatingAccount: '正在创建账号...',
    loginInvalid: '手机号或密码不正确。',
    loginFailed: '登录失败，请检查网络后重试。',
    registrationConflict: '该手机号已经注册。',
    registrationFailed: '注册失败，请检查表单后重试。',
    registrationSuccess: '账号已创建。',
    phonePlaceholder: '+86 138 0000 0000',
    emailPlaceholder: 'name@example.com',
    namePlaceholder: '请输入姓名',
    passwordHint: '密码长度为 8 至 72 个字符。',
  },
}
