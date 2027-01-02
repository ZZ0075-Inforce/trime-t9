// SPDX-FileCopyrightText: 2015 - 2027 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.core

import com.osfans.trime.core.data.BundledSettings
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class BundledSettingsTest :
    StringSpec({
        val theme = "t9_zhuyin_app.trime.yaml"
        val taiwan = "t9_zhuyin.taiwan.dict.yaml"
        val custom = "t9_zhuyin.custom.dict.yaml"

        fun sha256(text: String) = MessageDigest.getInstance("SHA-256")
            .digest(text.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }

        val bundled = mapOf(theme to sha256("new"), taiwan to sha256("new"), custom to sha256("template"))
        lateinit var user: File

        beforeTest { user = Files.createTempDirectory("t9").toFile() }
        afterTest { user.deleteRecursively() }

        fun makeWay(updated: Set<String>) = BundledSettings.makeWay(user, bundled, updated, File(user, "t9_backup/v"))

        "untouched copies go away, whatever the update brings" {
            user.resolve(theme).writeText("new")
            makeWay(emptySet()) shouldBe BundledSettings.Result(listOf(theme), emptyList(), emptyList())
            user.list()!!.toList().shouldBeEmpty()
        }

        "an edited file steps aside only for another version, and no backup is overwritten" {
            user.resolve(theme).writeText("mine")
            makeWay(emptySet()).isChanged shouldBe false
            user.resolve(theme).readText() shouldBe "mine"

            makeWay(setOf(theme)).setAside shouldBe listOf(theme)
            user.resolve(theme).exists() shouldBe false
            user.resolve(theme).writeText("mine again")
            makeWay(setOf(theme)).setAside shouldBe listOf(theme)
            user.resolve("t9_backup/v/$theme").readText() shouldBe "mine"
            user.resolve("t9_backup/v/$theme.2").readText() shouldBe "mine again"
        }

        "edited dictionaries stay in use" {
            user.resolve(taiwan).writeText("mine")
            makeWay(setOf(taiwan)) shouldBe BundledSettings.Result(emptyList(), emptyList(), listOf(taiwan))
            user.resolve(taiwan).readText() shouldBe "mine"
        }

        "the user's own files are never touched" {
            val own = listOf(custom, "default.custom.yaml", "t9_zhuyin_app.trime.custom.yaml", "t9_zhuyin_predict_user.txt")
            own.forEach { user.resolve(it).writeText("template") }
            makeWay(bundled.keys).isChanged shouldBe false
            own.forEach { user.resolve(it).readText() shouldBe "template" }
        }

        "every setting of rime-t9 comes with the app and is on the list" {
            val settings = File("../rime-t9").walkTopDown()
                .onEnter { it.name != "test" && it.name != "releases" }
                .filter { it.isFile && it.name.startsWith("t9_") }
                .map { it.toRelativeString(File("../rime-t9")) }
                .toList()
            settings shouldContain theme
            settings.forEach { File("src/main/assets/shared/$it").readBytes() shouldBe File("../rime-t9/$it").readBytes() }
            BundledSettings.handedOut.keys shouldNotContain custom
            (BundledSettings.handedOut.keys - "zh-hant-t-essay-bgw.gram" + custom).sorted() shouldBe settings.sorted()
            File("src/main/assets/shared/zh-hant-t-essay-bgw.gram").length() shouldBe 41_415_724L
        }
    })
