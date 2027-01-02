/*
 * SPDX-FileCopyrightText: 2015 - 2027 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.core.data

import java.io.File
import java.security.MessageDigest

/**
 * The nine-key settings that come with the app.
 *
 * Until 3.3.13-t9.3 they were handed out as files for the user folder, where the engine
 * prefers them to the bundled ones. So copies nobody has touched are removed from there,
 * and edited ones step aside when the app brings another version of them.
 * The user's own dictionary, `t9_zhuyin.custom.dict.yaml`, is not among them.
 */
object BundledSettings {
    const val BACKUP_DIR = "t9_backup"

    private const val DICTIONARY = ".dict.yaml"

    /** Every version handed out as a file, by SHA-256. Bundled versions need no entry. */
    internal val handedOut: Map<String, Set<String>> = mapOf(
        "t9_zhuyin.schema.yaml" to setOf(
            "a46301172a68c4c92012f60697002d5ffa828c1f2b6719aa114954e14cd2bfa8",
            "c16a87cc787e50018d3db9c64a6da03c3c3484978e880583d4f45092d4dc945a",
            "ea0836dd13456f51c8d7eed0880171783ffde45029d738aaa8ff144a6d825314",
            "e2d384bef38c650b4119202509454d15f1fbd90aab41241cd526b1054e1558f9",
        ),
        "t9_zhuyin_classic.schema.yaml" to setOf(
            "cc0dd18ee3dfeffdc6739a34a3ba33afd101606852ffdeabcf1cb718127856e1",
            "905c7195b003f788a0d18cf9bad58afbf801d82b82961e4385c0831a611f005e",
            "e6b3e98e83bd271f2496cc4a147930b6df2d8e76b31c6e7badf324fab1d1e09f",
            "f510bc416b21c25adec281f3a4dc693bdebcbbe46de1eb5cd81a81037fadfd15",
        ),
        "t9_zhuyin_app.trime.yaml" to setOf(
            "3a37053a7cea26e6a138e98dfa72703bcb363d36e8cb60313fd000725ab4f3f7",
            "5496004d7b14beee3828f96e906da474af8cc60ba475a212b03d60623658316a",
            "5e7d9caa0062e40c243d03ff93b6db71356eebf21dbebfd59c9b05994db01a49",
        ),
        "t9_zhuyin.dict.yaml" to setOf(
            "d84095c96f4e0d9ddc6221be31ea08066224c4c09c9062014eadd68ad7fab530",
        ),
        "t9_zhuyin.base.dict.yaml" to setOf(
            "caa37fd70c0ab7db9dfb0add481fcc82ffbeceab3dbdac5e10ae474086036bce",
        ),
        "t9_zhuyin.phrases.dict.yaml" to setOf(
            "8f704efda25f97b3b7625408769493907ab71054354dd4039f818a39d2159428",
        ),
        "t9_zhuyin.taiwan.dict.yaml" to setOf(
            "a3e2dd10c53d1f6bede676a271c57b1b5caa4f2f29e3ff6faa74cc20897e3244",
            "73ffccd94368d517a8fcbae4787d99208ddd5340b9a099850280ccee03f77d25",
        ),
        "t9_zhuyin_predict.txt" to setOf(
            "52becf9b7077a77b151778b884571bade1801a6bf3f4add2e6f35b4b8169445e",
        ),
        "lua/t9_zhuyin_data.lua" to setOf(
            "4806e915af0a4386206d9296d067c8cb51fd70ea33e8e88000f912d9ad10cc9b",
        ),
        "lua/t9_zhuyin_keys.lua" to setOf(
            "ca18e8bd5db518824931c34dc2d875448a683c2eb0f27dd9d843ba7908f2db64",
            "57ac3f1d08734e0056c5114d4ed27ca9e1337e21c33dc515abe18e871277e52a",
            "38040dd9c79e0d19b06f8803ce8c6ce4f7d2e2ebc34be8fecf7ff0885f8c44a5",
        ),
        "lua/t9_zhuyin_predict.lua" to setOf(
            "2125fc2befe8fc9488d2945852db3a6a4bcb6d286ff3b7b76bc880048b4c9607",
        ),
        "lua/t9_zhuyin_preedit.lua" to setOf(
            "5ca5b817cf04788e645dc0c237ac33409e02886ebd42577a06531a3bde75d5ee",
            "ed573bfca5753b13dc98283c629381b4171874c020c231564f2cb687093e90f0",
            "3d02adc52b81a69344c39a0503afab4f9521f07806ed17f924ec5ef0f068537f",
        ),
        "zh-hant-t-essay-bgw.gram" to setOf(
            "0488ebd6688f900a39200f2b794f2f99bcbf1e8fc27280ae4a2324b08b1559c1",
        ),
    )

    data class Result(
        val removed: List<String>,
        val setAside: List<String>,
        val kept: List<String>,
    ) {
        val isChanged get() = removed.isNotEmpty() || setAside.isNotEmpty()
    }

    /**
     * Makes way in [userDir] for the bundled settings.
     *
     * @param bundled SHA-256 of the bundled files by path
     * @param updated paths this version of the app brings in another version than before
     * @param backup where edited files go; edited dictionaries stay, as their words are in use
     */
    fun makeWay(
        userDir: File,
        bundled: Map<String, String>,
        updated: Set<String>,
        backup: File,
    ): Result {
        val removed = mutableListOf<String>()
        val setAside = mutableListOf<String>()
        val kept = mutableListOf<String>()
        for ((path, versions) in handedOut) {
            val current = bundled[path] ?: continue
            val file = File(userDir, path).takeIf { it.isFile } ?: continue
            val hash = sha256(file)
            when {
                hash == current || hash in versions -> if (file.delete()) removed += path

                path !in updated -> Unit

                path.endsWith(DICTIONARY) -> kept += path

                else -> if (moveTo(file, File(backup, path))) setAside += path
            }
        }
        return Result(removed, setAside, kept)
    }

    /** Never overwrites an earlier backup. */
    private fun moveTo(file: File, wanted: File): Boolean {
        wanted.parentFile?.mkdirs()
        val target = generateSequence(1) { it + 1 }
            .map { if (it == 1) wanted else File(wanted.parentFile, "${wanted.name}.$it") }
            .first { !it.exists() }
        if (file.renameTo(target)) return true
        return runCatching { file.copyTo(target) }.isSuccess && file.delete()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
