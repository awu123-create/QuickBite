/*
 * Test data:
 * - The shared customer address cache contains one address before deletion.
 * - DELETE /api/addresses/1 returns an empty address list.
 *
 * Expected result:
 * - Deleting an address writes the remaining list to the shared cache key.
 * - The profile and checkout features therefore observe the same updated list.
 * - 1 test, expected to pass.
 *
 * Test process:
 * 1. Seed a QueryClient with the canonical customer address query key.
 * 2. Call deleteAddressCommand with a mocked DELETE response.
 * 3. Assert the canonical cache now contains the remaining addresses.
 */
import type { CustomerAddress } from '@/shared/api/generated/models'
import { customerAddressesQueryKey } from '@/shared/domain/customerAddresses'
import { QueryClient } from '@tanstack/vue-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { deleteAddressCommand } from './commands'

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

function envelope(data: unknown): Response {
  return {
    ok: true,
    status: 200,
    json: async () => ({ code: 0, message: 'ok', data }),
  } as Response
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('profile address commands', () => {
  it('updates the shared address cache after deletion', async () => {
    const queryClient = new QueryClient()
    queryClient.setQueryData(customerAddressesQueryKey, [address])
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => envelope([])),
    )

    const remaining = await deleteAddressCommand(queryClient, address.addressId)

    expect(remaining).toEqual([])
    expect(queryClient.getQueryData(customerAddressesQueryKey)).toEqual([])
  })
})
