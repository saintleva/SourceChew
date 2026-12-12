package com.github.saintleva.sourcechew.data.storage

import com.github.saintleva.sourcechew.data.storage.content.sanitizeStorageName
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldStartWith

class StorageNameSanitizerTest : FunSpec({

    test("sanitizeStorageName formats standard names with hash") {
        val sanitized = sanitizeStorageName("main")
        sanitized shouldStartWith "main-"
    }

    test("sanitizeStorageName prevents collisions for names that sanitize to same base") {
        val sanitized1 = sanitizeStorageName("feature/login")
        val sanitized2 = sanitizeStorageName("feature_login")
        val sanitized3 = sanitizeStorageName("feature:login")

        sanitized1 shouldStartWith "feature_login-"
        sanitized2 shouldStartWith "feature_login-"
        sanitized3 shouldStartWith "feature_login-"

        // Hashes should differ, avoiding collisions!
        sanitized1 shouldNotBe sanitized2
        sanitized2 shouldNotBe sanitized3
        sanitized1 shouldNotBe sanitized3
    }

    test("sanitizeStorageName handles special dots and Windows reserved names") {
        val dotSanitized = sanitizeStorageName(".")
        dotSanitized shouldStartWith "_-"

        val dotDotSanitized = sanitizeStorageName("..")
        dotDotSanitized shouldStartWith "_-"

        val conSanitized = sanitizeStorageName("CON")
        conSanitized shouldStartWith "_-"

        val nulSanitized = sanitizeStorageName("nul")
        nulSanitized shouldStartWith "_-"
    }

    test("sanitizeStorageName truncates very long names") {
        val longName = "a".repeat(100)
        val sanitized = sanitizeStorageName(longName)
        val baseName = sanitized.substringBeforeLast("-")
        baseName.length shouldBe 50
    }
})
