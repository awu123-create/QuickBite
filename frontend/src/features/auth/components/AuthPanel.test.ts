import type { AuthUser } from '@/shared/api/generated/models'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import AuthPanel from './AuthPanel.vue'

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response
}

function createTestQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })
}

function mountAuthPanel() {
  return mount(AuthPanel, {
    global: {
      plugins: [
        [
          VueQueryPlugin,
          {
            queryClient: createTestQueryClient(),
          },
        ],
      ],
    },
  })
}

async function openRegistration(wrapper: ReturnType<typeof mountAuthPanel>): Promise<void> {
  const registerTab = wrapper
    .findAll('button')
    .find((button) => button.text().trim() === 'Create account')
  if (!registerTab) throw new Error('Registration tab was not found')
  await registerTab.trigger('click')
  await flushPromises()
}

function requestBody(fetchMock: ReturnType<typeof vi.fn<typeof fetch>>): Record<string, unknown> {
  const body = fetchMock.mock.calls[0]?.[1]?.body
  if (typeof body !== 'string') throw new Error('Expected a JSON request body')
  return JSON.parse(body) as Record<string, unknown>
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('AuthPanel', () => {
  it('signs in with phone number and password', async () => {
    const user: AuthUser = {
      userId: 3,
      email: null,
      fullName: 'Drew Chen',
      phone: '13800001003',
      role: 'COURIER',
    }
    const fetchMock = vi.fn<typeof fetch>(async () =>
      jsonResponse({ code: 0, message: 'ok', data: user }),
    )
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mountAuthPanel()

    const courierButton = wrapper
      .get('[data-testid="login-role-picker"]')
      .findAll('.qb-role-option')
      .find((button) => button.text().trim() === 'Courier')
    if (!courierButton) throw new Error('Login courier role button was not found')
    await courierButton.trigger('click')

    await wrapper.get('input[name="login-phone"]').setValue('13800001003')
    await wrapper.get('input[name="password"]').setValue('demo1234')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledWith(
      '/api/auth/login',
      expect.objectContaining({ method: 'POST' }),
    )
    expect(requestBody(fetchMock)).toEqual({
      phone: '13800001003',
      password: 'demo1234',
      role: 'COURIER',
    })
    expect(wrapper.emitted('authenticated')).toEqual([[user]])
  })

  it('registers a customer with phone and optional email omitted', async () => {
    const user: AuthUser = {
      userId: 45,
      email: null,
      fullName: 'Alex Customer',
      phone: '13800002002',
      role: 'CUSTOMER',
    }
    const fetchMock = vi.fn<typeof fetch>(async () =>
      jsonResponse({ code: 0, message: 'ok', data: user }, 201),
    )
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mountAuthPanel()
    await openRegistration(wrapper)

    await wrapper.get('input[name="register-full-name"]').setValue('Alex Customer')
    await wrapper.get('input[name="register-phone"]').setValue('13800002002')
    await wrapper.get('input[name="password"]').setValue('secret1234')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/auth/register')
    expect(requestBody(fetchMock)).toEqual({
      email: null,
      password: 'secret1234',
      fullName: 'Alex Customer',
      phone: '13800002002',
      role: 'CUSTOMER',
    })
    expect(wrapper.emitted('authenticated')).toEqual([[user]])
  })

  it('shows and submits initial store fields for merchant registration', async () => {
    const user: AuthUser = {
      userId: 44,
      email: null,
      fullName: 'Merchant Owner',
      phone: '13800002003',
      role: 'MERCHANT',
    }
    const fetchMock = vi.fn<typeof fetch>(async () =>
      jsonResponse({ code: 0, message: 'ok', data: user }, 201),
    )
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mountAuthPanel()
    await openRegistration(wrapper)

    const merchant = wrapper
      .get('[data-testid="register-role-picker"]')
      .findAll('.qb-role-option')
      .find((button) => button.text().trim() === 'Merchant')
    if (!merchant) throw new Error('Merchant role button was not found')
    await merchant.trigger('click')

    expect(wrapper.find('input[name="store-name"]').exists()).toBe(true)
    await wrapper.get('input[name="register-full-name"]').setValue('Merchant Owner')
    await wrapper.get('input[name="register-phone"]').setValue('13800002003')
    await wrapper.get('input[name="store-name"]').setValue('Test Kitchen')
    await wrapper.get('input[name="store-city"]').setValue('Shanghai')
    await wrapper.get('input[name="store-address"]').setValue('100 Test Road')
    await wrapper.get('input[name="store-phone"]').setValue('021-55502000')
    await wrapper.get('input[name="store-opening-hours"]').setValue('09:00-21:00')
    await wrapper.get('input[name="store-cuisine-type"]').setValue('Chinese')
    await wrapper.get('textarea[name="store-description"]').setValue('Neighborhood kitchen')
    await wrapper.get('input[name="password"]').setValue('secret1234')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(requestBody(fetchMock)).toEqual({
      email: null,
      password: 'secret1234',
      fullName: 'Merchant Owner',
      phone: '13800002003',
      role: 'MERCHANT',
      storeName: 'Test Kitchen',
      storeCity: 'Shanghai',
      storeAddress: '100 Test Road',
      storePhone: '021-55502000',
      storeOpeningHours: '09:00-21:00',
      storeCuisineType: 'Chinese',
      storeDescription: 'Neighborhood kitchen',
    })
  })

  it('submits an initial vehicle for courier registration', async () => {
    const user: AuthUser = {
      userId: 42,
      email: null,
      fullName: 'Drew Chen',
      phone: '13800001003',
      role: 'COURIER',
    }
    const fetchMock = vi.fn<typeof fetch>(async () =>
      jsonResponse({ code: 0, message: 'ok', data: user }, 201),
    )
    vi.stubGlobal('fetch', fetchMock)
    const wrapper = mountAuthPanel()
    await openRegistration(wrapper)

    const courier = wrapper
      .get('[data-testid="register-role-picker"]')
      .findAll('.qb-role-option')
      .find((button) => button.text().trim() === 'Courier')
    if (!courier) throw new Error('Courier role button was not found')
    await courier.trigger('click')

    expect(wrapper.find('input[name="store-name"]').exists()).toBe(false)
    await wrapper.get('input[name="register-full-name"]').setValue('Drew Chen')
    await wrapper.get('input[name="register-phone"]').setValue('13800001003')
    await wrapper.get('input[name="register-email"]').setValue('courier@quickbite.test')
    await wrapper.get('input[name="password"]').setValue('secret1234')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(requestBody(fetchMock)).toEqual({
      email: 'courier@quickbite.test',
      password: 'secret1234',
      fullName: 'Drew Chen',
      phone: '13800001003',
      role: 'COURIER',
      vehicleType: 'EBIKE',
    })
  })
})
