package com.example

import com.example.domain.AutoPilotCoordinator
import com.example.domain.BrokerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPilotCoordinatorTest {

    @Test
    fun hasMinimumCredentials_validatesHttpsAndBrokerSpecificFields() {
        assertTrue(
            AutoPilotCoordinator.hasMinimumCredentials(
                brokerType = BrokerType.ZERODHA,
                baseUrl = "https://api.kite.trade",
                clientCode = "AB1234",
                apiKey = "kitekey123",
                accessToken = "1234567890abcdef1234"
            )
        )
        // HTTP rejected
        assertFalse(
            AutoPilotCoordinator.hasMinimumCredentials(
                brokerType = BrokerType.ZERODHA,
                baseUrl = "http://api.kite.trade",
                clientCode = "AB1234",
                apiKey = "kitekey123",
                accessToken = "1234567890abcdef1234"
            )
        )
        // Short token rejected
        assertFalse(
            AutoPilotCoordinator.hasMinimumCredentials(
                brokerType = BrokerType.UPSTOX,
                baseUrl = "https://api.upstox.com",
                clientCode = "",
                apiKey = "",
                accessToken = "short"
            )
        )
        // Dhan requires clientCode
        assertFalse(
            AutoPilotCoordinator.hasMinimumCredentials(
                brokerType = BrokerType.DHAN,
                baseUrl = "https://api.dhan.co",
                clientCode = "",
                apiKey = "",
                accessToken = "1234567890abcdef1234"
            )
        )
        assertTrue(
            AutoPilotCoordinator.hasMinimumCredentials(
                brokerType = BrokerType.DHAN,
                baseUrl = "https://api.dhan.co",
                clientCode = "1100223344",
                apiKey = "",
                accessToken = "1234567890abcdef1234"
            )
        )
    }

    @Test
    fun extractAvailableMargin_parsesMajorIndianBrokerPayloads() {
        val kiteJson = """{"status":"success","data":{"equity":{"net":245678.5,"available":{"cash":190000.0}}}}"""
        assertEquals(245678.5, AutoPilotCoordinator.extractAvailableMargin(kiteJson, BrokerType.ZERODHA) ?: 0.0, 0.01)

        val angelJson = """{"status":true,"data":{"availablecash":"182340.75","net":"185000.00"}}"""
        assertEquals(182340.75, AutoPilotCoordinator.extractAvailableMargin(angelJson, BrokerType.ANGEL_ONE) ?: 0.0, 0.01)

        val upstoxJson = """{"status":"success","data":{"equity":{"available_margin":312450.25}}}"""
        assertEquals(312450.25, AutoPilotCoordinator.extractAvailableMargin(upstoxJson, BrokerType.UPSTOX) ?: 0.0, 0.01)

        val dhanJson = """{"dhanClientId":"1100","availabelBalance":155000.0}"""
        assertEquals(155000.0, AutoPilotCoordinator.extractAvailableMargin(dhanJson, BrokerType.DHAN) ?: 0.0, 0.01)

        val fyersJson = """{"fund_limit":[{"id":10,"title":"Available Balance","equityAmount":410200.5}]}"""
        assertEquals(410200.5, AutoPilotCoordinator.extractAvailableMargin(fyersJson, BrokerType.FYERS) ?: 0.0, 0.01)

        val customJson = """{"available_margin":125000.0}"""
        assertEquals(125000.0, AutoPilotCoordinator.extractAvailableMargin(customJson, BrokerType.CUSTOM_REST) ?: 0.0, 0.01)

        assertNull(AutoPilotCoordinator.extractAvailableMargin("invalid json", BrokerType.ZERODHA))
    }
}
