// SPDX-FileCopyrightText: 2015 - 2027 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.ime.core

import android.text.InputType
import android.view.inputmethod.EditorInfo
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class PredictionContextTest :
    BehaviorSpec({
        Given("the text before the cursor") {
            Then("the words at its end are what the next one follows") {
                PredictionContext.valueOf("今天") shouldBe "after:今天"
                PredictionContext.valueOf("好，今天") shouldBe "after:今天"
                PredictionContext.valueOf("OK 今天") shouldBe "after:今天"
            }

            Then("an empty editor or a mark is where a sentence starts") {
                PredictionContext.valueOf("") shouldBe "after:"
                PredictionContext.valueOf("今天嗎？") shouldBe "after:"
                PredictionContext.valueOf("今天\n") shouldBe "after:"
            }

            Then("there is no guess after letters, digits or an unknown text") {
                PredictionContext.valueOf("abc") shouldBe "off"
                PredictionContext.valueOf("今天3") shouldBe "off"
                PredictionContext.valueOf(null) shouldBe "off"
            }
        }

        Given("an editor") {
            val text = InputType.TYPE_CLASS_TEXT

            Then("plain text gets guesses") {
                PredictionContext.isAllowed(text, 0) shouldBe true
                PredictionContext.isAllowed(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, 0) shouldBe true
            }

            Then("passwords, addresses, numbers and private browsing do not") {
                listOf(
                    InputType.TYPE_TEXT_VARIATION_PASSWORD,
                    InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                    InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                    InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                    InputType.TYPE_TEXT_VARIATION_URI,
                ).forEach { PredictionContext.isAllowed(text or it, 0) shouldBe false }
                PredictionContext.isAllowed(InputType.TYPE_CLASS_NUMBER, 0) shouldBe false
                PredictionContext.isAllowed(InputType.TYPE_NULL, 0) shouldBe false
                PredictionContext.isAllowed(text, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) shouldBe false
            }
        }
    })
