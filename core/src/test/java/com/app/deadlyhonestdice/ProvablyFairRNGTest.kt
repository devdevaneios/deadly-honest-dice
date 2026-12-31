package com.app.deadlyhonestdice

import com.app.deadlyhonestdice.logic.ProvablyFairRNG
import com.app.deadlyhonestdice.utils.NumberUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Golden-vector regression gate for the canonical SHA-256 d6 contract.
 *
 * Constants are copied verbatim from docs/GOLDEN_VECTORS.md and are
 * the SAME values an outsider reproduces with `printf '%s' ... | sha256sum`.
 * The three (test / doc / external sha256sum) MUST agree byte-for-byte.
 */
class ProvablyFairRNGTest {

    private val rng = ProvablyFairRNG()

    private data class Vector(
        val face: Int,
        val nonce: Int,
        val serverSeed: String,
        val clientSeed: String,
        val serverSeedHash: String,
        val rollHash: String,
        val quipIdx8: Int
    )

    private val vectors = listOf(
        Vector(1, 2, "29860f4118e6c5711e30d801f697349dbf970cd9d68b1b8ca342995586fb0b89", "66c4d728fb28e09b8972593b421181c727d921eb3162bbbfb7d6eca704911402", "4dfe40911c09957257067de7b12913fa8a20265e11959e50a4fe59d2bca08c75", "e5a439fc9e4a3582aa12236f7d43516d2dd4a76ddf67f1f03c02f9990f687fcd", 2),
        Vector(2, 5, "d948fa5bebb8ba590b14f7d36f9a0a5ebabc71f2e1356ceaf0cdd2d36f5941f8", "1eb53dccef37664d968a5f7ad7cf424dc67f42b6845295c32c62b9ae53da4894", "09f530740e9a21910df9da5b5ab113e4ce2739840b353a26da615831208493de", "04711111bd99cec7dbe1d57a0b5fa0a89527f142145acd3e5a5ed2c39cb8e7fb", 7),
        Vector(3, 4, "3444b6d12991fb9df0e3c4001daa7da3550e9b606152d2b81bb9a388d218cb69", "45ad879eb170556a4e252ef1c680d2e9a19ca8a0e5a6a4a8a26f0b911ad4ef21", "21aff97ec8aa5f099d1cba16e17b9198f5e8be35ecf9bc74b41aaaca37dc7d50", "b0590aea19dfcf048d6931047e0b689cfc7fd61daff13b8d09a2a37edc106d0c", 4),
        Vector(4, 0, "e925e0d1710785064595478f7b431b442f52af1c55875a99db0ea9656d0e9cda", "16c2885525297d1180848aeac75b8fbddaf5e28db93c81cd95b65cf4fd93f906", "4256be8001f33394a979b93f7ff6bac294f11941c32c5012f44efe138f70d3c7", "b5427ed712f6f245585fd1cf695535c1cbaf72970da27b5a05f77903d08427b2", 5),
        Vector(5, 8, "44822b34a1664ac095cbef63afbbb350471ac23f0b2b98dd43f6154eb18e9ed5", "0a425daf3ea3928d43523f06c24f10f0a93a0a4fa9c74023f6b83d957793069b", "1acafb3230c65589e5019132ba86d91feb5145681b54ffa32d7d0f6b9ea19428", "c00ec88437bbc7963cb13c9da174df7cc7658d4d74b4ace6c46ecf755a2d1af8", 6),
        Vector(6, 7, "6128ec22a306875bfd03fe6cfc3686205c2abfddcf4cc29b7d47a4f813d7134a", "d2a753150e076f9b1b6400118d79d5f41c2617bba6df1064d4c41991fb92d7a9", "c634ca4f09cfff848fd87f5ac8e80d0f468b0b56935eec854ca85c748e1259a9", "9cd95539ea7f4d487120c74bf482ed4d1a951b095145643ffb98635f85bb57d0", 0),
        Vector(3, 42, "2c5f6d3108c370a0cb06ad155b8f227a010f806d669325756dcf814f69a92194", "f41f75dabe55b91765e43da7ebcf2a82af4ab8d2afb344f3d7cd3f08682075bb", "5a3d4f46ffea9475a34a81a6e6663c595abe7030494b8af9d3c16c68dbcc54ef", "d33aeeaa53c3aed6a6697116993c3a8c0a1b2c1383a11b34c8508a2ea516237a", 6),
        Vector(6, 1000, "b7b5fab0aa24eaa869364c0b01a3e09b396a813c5ae93ac3332ecaa59a81ad78", "74bb8c00b01c910bb950693bc9d761a9a5f10c20c988f6c89bf6e1550d98b927", "a16af151bdbb7a806ab8d827805923d2b8d02d3dff781b27a6d4cfc050c6e938", "06014225a257cf89cf162eac1da2ad9720cc83b751070f88c014309752542fe0", 1)
    )

    @Test
    fun allGoldenVectors_reproduceValueHashAndCommitment() {
        vectors.forEachIndexed { i, v ->
            val (value, hashHex) = rng.rollWithHash(v.serverSeed, v.clientSeed, v.nonce)
            assertEquals("vector #${i + 1} rollHash", v.rollHash, hashHex)
            assertEquals("vector #${i + 1} value", v.face, value)
            assertEquals("vector #${i + 1} serverSeedHash", v.serverSeedHash, rng.serverSeedHash(v.serverSeed))
            assertEquals("vector #${i + 1} roll==first", value, rng.roll(v.serverSeed, v.clientSeed, v.nonce))
        }
    }

    @Test
    fun allGoldenVectors_verifyRoundTripAccepts() {
        vectors.forEach { v ->
            assertTrue(rng.verify(v.serverSeed, v.serverSeedHash, v.clientSeed, v.nonce, v.face))
        }
    }

    @Test
    fun quipIndex_docConsistency_matchesTable() {
        // Contract-lock for Phase 4: quipIndex uses chars [8,16) of the SAME rollHash.
        vectors.forEachIndexed { i, v ->
            assertEquals("vector #${i + 1} quipIdx(8)", v.quipIdx8, NumberUtils.quipIndex(v.rollHash, 8))
        }
    }

    // ---- verify() rejection cases (golden vector #4 as anchor) ----
    private val v4 = vectors[3]

    @Test
    fun verify_rejects_wrong_value() {
        assertFalse(rng.verify(v4.serverSeed, v4.serverSeedHash, v4.clientSeed, v4.nonce, 3))
    }

    @Test
    fun verify_rejects_tampered_commitment() {
        assertFalse(rng.verify(v4.serverSeed, "00".repeat(32), v4.clientSeed, v4.nonce, v4.face))
    }

    // ---- length-guard (require) rejection tests ----
    @Test(expected = IllegalArgumentException::class)
    fun rollWithHash_rejects_short_serverSeed() {
        rng.rollWithHash("00".repeat(31) + "0", v4.clientSeed, 0) // 63 chars
    }

    @Test(expected = IllegalArgumentException::class)
    fun rollWithHash_rejects_long_clientSeed() {
        rng.rollWithHash(v4.serverSeed, "0".repeat(65), 0) // 65 chars
    }

    // ---- hardening: verify() must RETURN false (never throw) on adversarial input ----
    @Test
    fun verify_returns_false_on_short_serverSeed() {
        assertFalse(rng.verify("abc", v4.serverSeedHash, v4.clientSeed, v4.nonce, v4.face))
    }

    @Test
    fun verify_returns_false_on_uppercase_serverSeed() {
        // Uppercase breaks the external `sha256sum` recipe → not a valid seed.
        assertFalse(rng.verify(v4.serverSeed.uppercase(), v4.serverSeedHash, v4.clientSeed, v4.nonce, v4.face))
    }

    @Test
    fun verify_returns_false_on_nonHex_clientSeed() {
        assertFalse(rng.verify(v4.serverSeed, v4.serverSeedHash, "z".repeat(64), v4.nonce, v4.face))
    }

    // ---- NumberUtils guards ----
    @Test(expected = IllegalArgumentException::class)
    fun quipIndex_rejects_nonPositive_total() {
        NumberUtils.quipIndex(v4.rollHash, 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun faceFromHash_rejects_short_hash() {
        NumberUtils.faceFromHash("abc")
    }
}
