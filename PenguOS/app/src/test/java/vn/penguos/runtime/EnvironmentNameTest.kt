package vn.penguos.runtime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvironmentNameTest {
    @Test
    fun acceptsSafeEnvironmentNames() {
        assertTrue("Debian-Dev".matches(Regex("[A-Za-z][A-Za-z0-9 ._-]{1,27}")))
        assertTrue("Ubuntu 24.04".matches(Regex("[A-Za-z][A-Za-z0-9 ._-]{1,27}")))
    }

    @Test
    fun rejectsShellMetacharactersAndPathSeparators() {
        assertFalse("linux;rm".matches(Regex("[A-Za-z][A-Za-z0-9 ._-]{1,27}")))
        assertFalse("../linux".matches(Regex("[A-Za-z][A-Za-z0-9 ._-]{1,27}")))
        assertFalse("linux\u0000bad".matches(Regex("[A-Za-z][A-Za-z0-9 ._-]{1,27}")))
    }
}
