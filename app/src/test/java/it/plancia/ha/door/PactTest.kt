package it.plancia.ha.door

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Il patto con myGlass, in quello che dipende dalla sua versione. */
class PactTest {

    @Test
    fun `chi vive in casa va solo a una myGlass che lo sa mostrare, dal versionCode 700`() {
        assertFalse("la 0.6.0", knowsPeople(600))
        assertFalse("una 0.6.1", knowsPeople(601))
        assertFalse("una 0.6.99", knowsPeople(699))
        assertTrue("la 0.7.0", knowsPeople(700))
        assertTrue("una 1.0.0", knowsPeople(10_000))
        assertFalse("una versione che Android non dice", knowsPeople(0))
    }
}
