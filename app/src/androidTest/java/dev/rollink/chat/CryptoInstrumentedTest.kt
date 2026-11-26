package dev.rollink.chat

import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.rollink.chat.data.Crypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on a device because the key lives in the real Android Keystore; a JVM test cannot
 * prove that the sealed profile survives a process restart or that tampering is rejected.
 */
@RunWith(AndroidJUnit4::class)
class CryptoInstrumentedTest {

    @Test
    fun sealedTextRoundTripsThroughTheKeystore() {
        val plain = """{"token":"tok-123","conversations":[]}"""
        val sealed = Crypto.seal(plain)

        assertNotEquals("the profile must not be stored in the clear", plain, sealed)
        assertEquals(plain, Crypto.open(sealed))
    }

    @Test
    fun everySealUsesAFreshIv() {
        val plain = "pesan yang sama"
        assertNotEquals("GCM must never reuse an IV", Crypto.seal(plain), Crypto.seal(plain))
    }

    @Test
    fun tamperedCiphertextIsRejected() {
        val raw = Base64.decode(Crypto.seal("rahasia"), Base64.NO_WRAP)
        raw[raw.size - 1] = (raw[raw.size - 1].toInt() xor 0x01).toByte()

        assertNull(
            "a modified tag must not decrypt",
            Crypto.open(Base64.encodeToString(raw, Base64.NO_WRAP)),
        )
    }

    @Test
    fun truncatedCiphertextIsRejectedInsteadOfCrashing() {
        val raw = Base64.decode(Crypto.seal("rahasia"), Base64.NO_WRAP)
        val truncated = raw.copyOfRange(0, raw.size - 4)

        assertNull(Crypto.open(Base64.encodeToString(truncated, Base64.NO_WRAP)))
    }
}
