package tm.dafcargo.asia.gps.cloud

import org.junit.Assert.*
import org.junit.Test
import tm.dafcargo.asia.gps.GpsSample

class GpsCloudTest {
    private val valid = GpsSample(
        tripId = "test-trip", seq = 1, measuredAtMillis = 1000, stateChangedAtMillis = 1000,
        lat = 39.0, lon = 58.0, speedKmh = 45.0, accuracyMeters = 5.0, distanceMeters = 0.0,
        stoppedSinceMillis = null, active = true, terminalReason = null,
    )

    @Test fun generatedSecretsContain128Bits() {
        val samples = List(512) { PairingSecrets.newSecret() }
        assertTrue(samples.all { PairingSecrets.isSecret(it) && it.length == 32 })
        assertEquals(samples.size, samples.toSet().size)
        assertTrue(samples.all { PairingSecrets.isHash(PairingSecrets.hashCode(it)) })
    }

    @Test fun hashesDeterministicallyAndNormalizesUserInput() {
        val secret = "0123456789abcdef0123456789abcdef"
        assertEquals(secret, PairingSecrets.normalize(" 01234567-89AB-CDEF-0123-456789ABCDEF "))
        assertEquals("3eb1bd439947eb762998e566ccc2e099c791118b2f40579cc4f7da2b5061b7f9",
            PairingSecrets.hashCode(secret))
        assertEquals(600_000L, PairingSecrets.VALID_MS)
    }

    @Test fun rejectsShortOrMalformedInvitations() {
        assertFalse(PairingSecrets.isSecret("123456"))
        assertFalse(PairingSecrets.isSecret("z".repeat(32)))
        assertFalse(PairingSecrets.isSecret("a".repeat(31)))
        assertFalse(PairingSecrets.isHash("a".repeat(32)))
        assertThrows(IllegalArgumentException::class.java) { PairingSecrets.hashCode("bad") }
    }

    @Test fun validMeasuredFix() {
        assertTrue(SampleValidation.valid(valid))
        assertTrue(SampleValidation.valid(valid.copy(speedKmh = null, accuracyMeters = null)))
    }

    @Test fun rejectsInvalidCoordinatesAndUnknownActiveFix() {
        assertFalse(SampleValidation.valid(valid.copy(lat = null)))
        assertFalse(SampleValidation.valid(valid.copy(lat = 90.1)))
        assertFalse(SampleValidation.valid(valid.copy(lon = -181.0)))
        assertFalse(SampleValidation.valid(valid.copy(lat = Double.NaN)))
        assertFalse(SampleValidation.valid(valid.copy(lat = null, lon = null, speedKmh = null, accuracyMeters = null)))
    }

    @Test fun rejectsInvalidSpeedDistanceTimeAndSequence() {
        assertFalse(SampleValidation.valid(valid.copy(speedKmh = -1.0)))
        assertFalse(SampleValidation.valid(valid.copy(speedKmh = 501.0)))
        assertFalse(SampleValidation.valid(valid.copy(distanceMeters = Double.POSITIVE_INFINITY)))
        assertFalse(SampleValidation.valid(valid.copy(distanceMeters = -1.0)))
        assertFalse(SampleValidation.valid(valid.copy(measuredAtMillis = 0)))
        assertFalse(SampleValidation.valid(valid.copy(stateChangedAtMillis = 999)))
        assertFalse(SampleValidation.valid(valid.copy(stoppedSinceMillis = 1001)))
        assertFalse(SampleValidation.valid(valid.copy(seq = 0)))
        assertFalse(SampleValidation.valid(valid.copy(tripId = "bad/trip")))
    }

    @Test fun terminalReasonsAndRevocationAreExplicit() {
        assertFalse(SampleValidation.valid(valid.copy(active = false)))
        assertFalse(SampleValidation.valid(valid.copy(terminalReason = "PAUSED")))
        assertTrue(SampleValidation.valid(valid.copy(active = false, terminalReason = "PAUSED")))
        assertTrue(SampleValidation.valid(valid.copy(active = false, terminalReason = "FINISHED")))
        assertTrue(SampleValidation.valid(valid.copy(
            active = false, terminalReason = "INTERRUPTED", lat = null, lon = null,
            speedKmh = null, accuracyMeters = null,
        )))
        assertFalse(SampleValidation.valid(valid.copy(active = false, terminalReason = "REVOKED")))
        val revoked = valid.copy(active = false, terminalReason = "REVOKED", lat = null, lon = null,
            speedKmh = null, accuracyMeters = null, stoppedSinceMillis = null, distanceMeters = 0.0)
        assertTrue(SampleValidation.valid(revoked))
        assertFalse(SampleValidation.valid(revoked.copy(distanceMeters = 1.0)))
        assertFalse(SampleValidation.valid(revoked.copy(speedKmh = 0.0)))
    }

    private val cost = CostShare(
        id = "cost-test", generation = "a".repeat(64), tripId = "test-trip",
        savedAtMillis = 1000, distanceKm = "125.50", consumption = "30.5",
        fuelPrice = "1.25", roadCosts = "0", gross = null, currency = "USD",
    )

    @Test fun exactDecimalCostInputsAndUnknownGross() {
        assertTrue(CostValidation.valid(cost))
        assertTrue(CostValidation.valid(cost.copy(tripId = null, gross = "0.00")))
        assertTrue(CostValidation.valid(cost.copy(roadCosts = "1000000000000.000")))
        assertTrue(CostValidation.valid(cost.copy(currency = "IRR")))
    }

    @Test fun costRejectsUnsafeFields() {
        assertFalse(CostValidation.valid(cost.copy(id = "bad/id")))
        assertFalse(CostValidation.valid(cost.copy(generation = "b".repeat(32))))
        assertFalse(CostValidation.valid(cost.copy(tripId = "bad/id")))
        assertFalse(CostValidation.valid(cost.copy(savedAtMillis = 0)))
        assertFalse(CostValidation.valid(cost.copy(distanceKm = "0.000")))
        assertFalse(CostValidation.valid(cost.copy(consumption = "-1")))
        assertFalse(CostValidation.valid(cost.copy(fuelPrice = "-1")))
        assertFalse(CostValidation.valid(cost.copy(roadCosts = "1000000000001")))
        assertFalse(CostValidation.valid(cost.copy(gross = "1e9")))
        assertFalse(CostValidation.valid(cost.copy(gross = "1234.1234567890123")))
        assertFalse(CostValidation.valid(cost.copy(currency = "FAKE")))
    }

}
