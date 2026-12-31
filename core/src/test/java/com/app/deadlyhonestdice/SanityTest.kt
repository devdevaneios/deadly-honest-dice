package com.app.deadlyhonestdice

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Wave 0 sanity test: its only job is to prove that the JVM unit-test source set
 * (`app/src/test`) compiles Kotlin sources and runs under JUnit4 on this module.
 * The golden-vector regression gate (Plan 02) is built on top of this harness.
 */
class SanityTest {
    @Test
    fun twoPlusTwoIsFour() {
        assertEquals(4, 2 + 2)
    }
}
