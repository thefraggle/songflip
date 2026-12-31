package de.goork.songflip.core.analytics

import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformCountryCodeTest {

    @Test
    fun simCountryOverridesUsUiLocale() {
        assertEquals(
            "IN",
            resolveSystemCountryCode(
                simCountryIso = "in",
                networkCountryIso = "us",
                isCdma = false,
                localeCountry = "US"
            )
        )
    }

    @Test
    fun networkCountryUsedWhenSimIsBlankAndNotCdma() {
        assertEquals(
            "PL",
            resolveSystemCountryCode(
                simCountryIso = "",
                networkCountryIso = "pl",
                isCdma = false,
                localeCountry = "US"
            )
        )
    }

    @Test
    fun cdmaNetworkCountryIsIgnoredAndFallsBackToLocale() {
        assertEquals(
            "BR",
            resolveSystemCountryCode(
                simCountryIso = null,
                networkCountryIso = "cn",
                isCdma = true,
                localeCountry = "BR"
            )
        )
    }

    @Test
    fun wifiDeviceWithoutSimOrNetworkFallsBackToLocale() {
        assertEquals(
            "FR",
            resolveSystemCountryCode(
                simCountryIso = null,
                networkCountryIso = "",
                isCdma = false,
                localeCountry = "fr"
            )
        )
    }

    @Test
    fun invalidCodesAreRejectedAndEmptySourcesReturnDefaultFallback() {
        assertEquals(
            "DE",
            resolveSystemCountryCode(
                simCountryIso = "USA",
                networkCountryIso = "12",
                isCdma = false,
                localeCountry = "404"
            )
        )
        assertEquals(
            "DE",
            resolveSystemCountryCode(
                simCountryIso = "d1",
                networkCountryIso = " ",
                isCdma = false,
                localeCountry = null
            )
        )
    }
}
