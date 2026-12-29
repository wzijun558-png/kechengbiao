package com.coursetable.app.util

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArtifactIntegrityTest {
    @get:Rule val temp=TemporaryFolder()
    @Test fun oldMd5AndNewSha256AreCompatible() {
        val f=temp.newFile("public-fixture.txt").apply { writeText("abc") }
        assertNull(ArtifactIntegrity.verify(f,3,"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad","900150983cd24fb0d6963f7d28e17f72"))
        assertNull(ArtifactIntegrity.verify(f,0,"","900150983cd24fb0d6963f7d28e17f72"))
    }
    @Test fun incorrectHashOrSizeCannotPass() {
        val f=temp.newFile("bad-fixture.txt").apply { writeText("abc") }
        assertNotNull(ArtifactIntegrity.verify(f,4,"",""))
        assertNotNull(ArtifactIntegrity.verify(f,3,"bad",""))
        assertNotNull(ArtifactIntegrity.verify(f,3,"","bad"))
    }
}
