// SPDX-FileCopyrightText: 2015 - 2027 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.core

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain

class RimePropertyMessageTest :
    BehaviorSpec({
        Given("a property notification of the engine") {
            // the number the native side uses for it
            val message = RimeMessage.nativeCreate(11, arrayOf("t9_predict=after:a=b"))

            Then("it is split at the first equals sign") {
                message shouldBe RimeMessage.PropertyMessage(
                    RimeMessage.PropertyMessage.Data("t9_predict", "after:a=b"),
                )
            }

            Then("the log does not show the value") {
                message.toString() shouldNotContain "after"
            }
        }

        Given("a prediction") {
            Then("it has the number the response handler uses") {
                RimeMessage.nativeCreate(12, arrayOf(listOf("早上"))) shouldBe
                    RimeMessage.PredictionMessage(listOf("早上"))
            }
        }
    })
