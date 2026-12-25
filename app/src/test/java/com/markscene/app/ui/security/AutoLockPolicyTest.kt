package com.markscene.app.ui.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLockPolicyTest {

    private val graceMs = 1_000L

    @Test
    fun `locks when the app goes to the background`() {
        val policy = AutoLockPolicy(graceMs)

        assertTrue(policy.onStop(autoLockEnabled = true, isChangingConfigurations = false, nowMs = 0L))
    }

    @Test
    fun `locks every time it is backgrounded not only the first time`() {
        val policy = AutoLockPolicy(graceMs)

        assertTrue(policy.onStop(autoLockEnabled = true, isChangingConfigurations = false, nowMs = 0L))
        assertFalse(policy.onStart(autoLockEnabled = true, nowMs = 10L))
        policy.onResume()
        assertTrue(policy.onStop(autoLockEnabled = true, isChangingConfigurations = false, nowMs = 20L))
    }

    @Test
    fun `does not lock when auto lock is off`() {
        val policy = AutoLockPolicy(graceMs)

        assertFalse(policy.onStop(autoLockEnabled = false, isChangingConfigurations = false, nowMs = 0L))
    }

    @Test
    fun `does not lock on rotation`() {
        val policy = AutoLockPolicy(graceMs)

        assertFalse(policy.onStop(autoLockEnabled = true, isChangingConfigurations = true, nowMs = 0L))
    }

    @Test
    fun `does not lock while a picker the app launched is open`() {
        val policy = AutoLockPolicy(graceMs)

        policy.onPickerLaunched()

        assertFalse(policy.onStop(autoLockEnabled = true, isChangingConfigurations = false, nowMs = 0L))
        assertFalse(policy.onStart(autoLockEnabled = true, nowMs = 500L))
    }

    @Test
    fun `locks on return when the picker was left open longer than the grace period`() {
        val policy = AutoLockPolicy(graceMs)

        policy.onPickerLaunched()

        assertFalse(policy.onStop(autoLockEnabled = true, isChangingConfigurations = false, nowMs = 0L))
        assertTrue(policy.onStart(autoLockEnabled = true, nowMs = graceMs + 1))
    }

    @Test
    fun `picker exemption ends once the app is resumed`() {
        val policy = AutoLockPolicy(graceMs)

        policy.onPickerLaunched()
        assertFalse(policy.onStop(autoLockEnabled = true, isChangingConfigurations = false, nowMs = 0L))
        assertFalse(policy.onStart(autoLockEnabled = true, nowMs = 100L))
        policy.onResume()

        assertTrue(policy.onStop(autoLockEnabled = true, isChangingConfigurations = false, nowMs = 200L))
    }
}
