package com.IceCreamQAQ.KVUE.gradle

import org.gradle.api.GradleException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CompilerCompatibilityTest {
    @Test fun selectsByCompilerAbi() {
        assertEquals("kvue-compiler-plugin-kotlin-2.3.21", compilerArtifact("2.3.21"))
        for (version in listOf("2.4.0", "2.4.10")) {
            assertEquals("kvue-compiler-plugin-kotlin-2.4.0", compilerArtifact(version))
        }
        for (version in listOf("2.4.20", "2.4.21", "2.5.0")) {
            assertEquals("kvue-compiler-plugin", compilerArtifact(version))
        }
    }

    @Test fun refusesUntestedPatchAndPreviewInsteadOfGuessingAnAbi() {
        for (version in listOf("2.3.20", "2.4.22", "2.5.0-RC", "2.6.0")) {
            val error = assertFailsWith<GradleException> { compilerArtifact(version) }
            assertTrue(error.message.orEmpty().contains("Kotlin $version"))
        }
    }
}
