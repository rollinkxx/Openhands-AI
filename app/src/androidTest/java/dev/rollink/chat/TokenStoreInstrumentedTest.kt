package dev.rollink.chat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.rollink.chat.data.TokenStore
import dev.rollink.chat.domain.ConversationMeta
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TokenStoreInstrumentedTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    @After
    fun wipe() {
        TokenStore(context).clear()
    }

    private fun profile(token: String) = TokenStore.Profile(
        token = token,
        userId = "u-1",
        conversations = listOf(ConversationMeta("c-1", "Riset", draft = "belum terkirim")),
        activeConversationId = "c-1",
    )

    @Test
    fun aSavedProfileComesBackFromASecondInstance() {
        TokenStore(context).save(profile("tok-a"))

        val reloaded = TokenStore(context).load()

        assertEquals("tok-a", reloaded?.token)
        assertEquals("belum terkirim", reloaded?.conversations?.first()?.draft)
    }

    @Test
    fun clearRemovesTheTokenForGood() {
        val store = TokenStore(context)
        store.save(profile("tok-a"))
        assertTrue(store.load() != null)

        store.clear()

        assertNull("logout must not leave a usable profile behind", TokenStore(context).load())
    }
}
