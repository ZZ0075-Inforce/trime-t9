// SPDX-FileCopyrightText: 2015 - 2026 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.data.theme

import com.osfans.trime.data.theme.model.KeyActionToken
import com.osfans.trime.ime.keyboard.KeyAction
import com.osfans.trime.ime.keyboard.KeyCode
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

/** The nine-key theme of this fork must load without a single finding. */
class T9ThemeTest :
    BehaviorSpec({
        beforeTest { KeyCode.androidKeyNameToCode = { 1 } }
        afterSpec { KeyCode.androidKeyNameToCode = KeyCode.defaultAndroidKeyNameToCode }

        Given("the nine-key theme") {
            val (theme, node) = ThemeTestSupport.themeAndNode("../rime-t9/t9_zhuyin_app.trime.yaml")

            Then("the diagnostics find nothing") {
                ThemeDiagnostics
                    .lint(theme, node) { it.removePrefix("0x").toLongOrNull(16)?.toInt() }
                    .shouldBeEmpty()
                ThemeDiagnostics.presetDiagnostics(theme.presetKeys).shouldBeEmpty()
            }

            Then("the punctuation column makes room for the readings in both layouts") {
                listOf("t9_zhuyin", "t9_zhuyin_classic").forEach { keyboard ->
                    theme.presetKeyboards.getValue(keyboard).keys
                        .filter { it.readingList }
                        .map { it.click } shouldBe listOf("？", "！", "…", "：").map { KeyActionToken.Plain(it) }
                }
            }

            Then("the space keys slide after a hold and flick to the other keyboard") {
                listOf("t9_zhuyin" to "sk_space", "letter" to "sk_space_en").forEach { (keyboard, name) ->
                    val action = KeyAction(KeyActionToken.Plain(name), theme.presetKeys)
                    action.isHoldSlideCursor shouldBe true
                    action.isSlideCursor shouldBe false

                    val key = theme.presetKeyboards.getValue(keyboard).keys
                        .single { it.click == KeyActionToken.Plain(name) }
                    key.swipeLeft shouldBe key.swipeRight
                }
            }
        }
    })
