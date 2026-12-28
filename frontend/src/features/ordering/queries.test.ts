/*
 * Test data:
 * - The ordering feature defines its customer address query key.
 * - The shared customer address query key is the canonical cross-feature key.
 *
 * Expected result:
 * - Both keys are identical, so profile mutations invalidate checkout data.
 * - 1 test, expected to pass.
 *
 * Test process:
 * 1. Import the two constants and compare them directly.
 */
import { customerAddressesQueryKey } from '@/shared/domain/customerAddresses'
import { describe, expect, it } from 'vitest'
import { orderingQueryKeys } from './queries'

describe('ordering address cache key', () => {
  it('uses the shared customer address query key', () => {
    expect(orderingQueryKeys.addresses).toEqual(customerAddressesQueryKey)
  })
})
