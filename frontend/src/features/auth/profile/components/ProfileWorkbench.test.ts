/*
 * Test data:
 * - Signed-in customer Alex Morgan has one default address at 88 West Nanjing Road.
 * - The profile PATCH changes the name; the address POST creates a second address.
 *
 * Expected result:
 * - The page renders the profile and address book for the customer.
 * - Saving the profile sends PATCH /api/auth/me with the edited name.
 * - Adding an address sends POST /api/addresses with the form payload.
 * - The add-address action stays disabled until the address list loads.
 * - 3 tests, expected to pass.
 */
import type { AuthUser, CustomerAddress } from '@/shared/api/generated/models'
import { UserRole } from '@/shared/api/generated/models/userRole'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ProfileWorkbench from './ProfileWorkbench.vue'

const user: AuthUser = {
  userId: 1,
  email: 'alex@quickbite.test',
  fullName: 'Alex Morgan',
  phone: '13800001001',
  role: UserRole.CUSTOMER,
}

const address: CustomerAddress = {
  addressId: 1,
  label: 'Home',
  recipientName: 'Alex Morgan',
  recipientPhone: '13800001001',
  city: 'Shanghai',
  addressLine: '88 West Nanjing Road, Apt 602',
  isDefault: true,
  createdAt: '2026-12-20T10:00:00',
  updatedAt: '2026-12-20T10:00:00',
}

function jsonResponse(body: unknown, status = 200): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response
}

function envelope(data: unknown): Response {
  return jsonResponse({ code: 0, message: 'ok', data })
}

function mountWorkbench() {
  return mount(ProfileWorkbench, {
    global: {
      plugins: [
        [
          VueQueryPlugin,
          {
            queryClient: new QueryClient({
              defaultOptions: { queries: { retry: false } },
            }),
          },
        ],
      ],
    },
  })
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('ProfileWorkbench', () => {
  it('renders the customer profile and saves an edited name', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url.endsWith('/api/auth/me') && (init?.method ?? 'GET') === 'GET') return envelope(user)
      if (url.endsWith('/api/addresses') && (init?.method ?? 'GET') === 'GET') {
        return envelope([address])
      }
      if (url.endsWith('/api/auth/me') && init?.method === 'PATCH') {
        const body = JSON.parse(String(init.body)) as { fullName: string }
        return envelope({ ...user, fullName: body.fullName })
      }
      throw new Error(`Unexpected request: ${init?.method ?? 'GET'} ${url}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWorkbench()
    await vi.waitFor(() => expect(wrapper.text()).toContain('Alex Morgan'))
    expect(wrapper.text()).toContain('Home')
    expect(wrapper.text()).toContain('88 West Nanjing Road')

    await wrapper.get('input[name="profile-full-name"]').setValue('Alex M. Morgan')
    await wrapper.get('form.qb-profile-form').trigger('submit')
    await flushPromises()

    const patchCall = fetchMock.mock.calls.find(
      ([input, init]) => String(input).endsWith('/api/auth/me') && init?.method === 'PATCH',
    )
    expect(JSON.parse(String(patchCall?.[1]?.body))).toEqual({
      fullName: 'Alex M. Morgan',
      phone: '13800001001',
    })
    await vi.waitFor(() => expect(wrapper.text()).toContain('Profile updated.'))
  })

  it('adds an address through the address form', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input)
      if (url.endsWith('/api/auth/me') && (init?.method ?? 'GET') === 'GET') return envelope(user)
      if (url.endsWith('/api/addresses') && (init?.method ?? 'GET') === 'GET') {
        return envelope([address])
      }
      if (url.endsWith('/api/addresses') && init?.method === 'POST') {
        const body = JSON.parse(String(init.body)) as Record<string, unknown>
        return envelope({ ...address, ...body, addressId: 2, isDefault: false })
      }
      throw new Error(`Unexpected request: ${init?.method ?? 'GET'} ${url}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWorkbench()
    await vi.waitFor(() => expect(wrapper.text()).toContain('Alex Morgan'))

    const addButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('Add address'))
    if (!addButton) throw new Error('Add address button was not found')
    await addButton.trigger('click')

    await wrapper.get('input[name="address-label"]').setValue('Office')
    await wrapper.get('input[name="address-recipient-name"]').setValue('Alex Morgan')
    await wrapper.get('input[name="address-recipient-phone"]').setValue('13800001001')
    await wrapper.get('input[name="address-city"]').setValue('Shanghai')
    await wrapper.get('input[name="address-line"]').setValue('100 Century Avenue')
    await wrapper.get('form.qb-profile-address-form').trigger('submit')
    await flushPromises()

    const postCall = fetchMock.mock.calls.find(
      ([input, init]) => String(input).endsWith('/api/addresses') && init?.method === 'POST',
    )
    expect(JSON.parse(String(postCall?.[1]?.body))).toEqual({
      label: 'Office',
      recipientName: 'Alex Morgan',
      recipientPhone: '13800001001',
      city: 'Shanghai',
      addressLine: '100 Century Avenue',
      isDefault: false,
    })
  })

  it('disables adding addresses until the address list has loaded', async () => {
    let resolveAddresses: (response: Response) => void = () => undefined
    const pendingAddresses = new Promise<Response>((resolve) => {
      resolveAddresses = resolve
    })
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const url = String(input)
      if (url.endsWith('/api/auth/me')) return envelope(user)
      if (url.endsWith('/api/addresses')) return pendingAddresses
      throw new Error(`Unexpected request: ${url}`)
    })
    vi.stubGlobal('fetch', fetchMock)

    const wrapper = mountWorkbench()
    await vi.waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2))

    const addButton = wrapper
      .findAll('button')
      .find((button) => button.text().includes('Add address'))
    if (!addButton) throw new Error('Add address button was not found')
    expect(addButton.attributes('disabled')).toBeDefined()

    resolveAddresses(envelope([address]))
    await flushPromises()

    await vi.waitFor(() => expect(addButton.attributes('disabled')).toBeUndefined())
  })
})
