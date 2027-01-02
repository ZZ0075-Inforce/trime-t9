// SPDX-FileCopyrightText: 2015 - 2027 Rime community
//
// SPDX-License-Identifier: GPL-3.0-or-later

package com.osfans.trime.util

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class CharactersTest :
    StringSpec({
        "the last character stays in one piece" {
            "".takeLastCharacter() shouldBe ""
            "今天".takeLastCharacter() shouldBe "天"
            "好\uD83D\uDE00".takeLastCharacter() shouldBe "\uD83D\uDE00"
            "cafe\u0301".takeLastCharacter() shouldBe "e\u0301"
        }
    })
