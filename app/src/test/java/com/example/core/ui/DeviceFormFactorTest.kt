package com.example.core.ui

import com.example.core.model.DeviceLayoutMode
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceFormFactorTest {

    @Test
    fun detectDeviceFormFactor_distinguishesPhoneAndTablet() {
        assertEquals(DeviceFormFactor.PHONE, detectDeviceFormFactor(412, 412, 915))
        assertEquals(DeviceFormFactor.PHONE, detectDeviceFormFactor(393, 851, 393))
        assertEquals(DeviceFormFactor.TABLET, detectDeviceFormFactor(600, 600, 960))
        assertEquals(DeviceFormFactor.TABLET, detectDeviceFormFactor(800, 1280, 800))
        assertEquals(DeviceFormFactor.TABLET, detectDeviceFormFactor(540, 720, 840))
    }

    @Test
    fun resolveEffectiveDeviceFormFactor_respectsManualOverride() {
        assertEquals(
            DeviceFormFactor.PHONE,
            resolveEffectiveDeviceFormFactor(DeviceFormFactor.PHONE, DeviceLayoutMode.AUTO),
        )
        assertEquals(
            DeviceFormFactor.TABLET,
            resolveEffectiveDeviceFormFactor(DeviceFormFactor.TABLET, DeviceLayoutMode.AUTO),
        )
        assertEquals(
            DeviceFormFactor.TABLET,
            resolveEffectiveDeviceFormFactor(DeviceFormFactor.PHONE, DeviceLayoutMode.TABLET),
        )
        assertEquals(
            DeviceFormFactor.PHONE,
            resolveEffectiveDeviceFormFactor(DeviceFormFactor.TABLET, DeviceLayoutMode.PHONE),
        )
    }
}
