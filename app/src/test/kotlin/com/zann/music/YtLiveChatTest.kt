package com.zann.music

import com.zann.music.data.youtube.YtLiveChat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YtLiveChatTest {
    @Test
    fun readsOpeningToken() {
        val json = """{"contents":{"twoColumnWatchNextResults":{"conversationBar":{"liveChatRenderer":{"continuations":[{"reloadContinuationData":{"continuation":"abc"}}]}}}}}"""
        assertEquals("abc", YtLiveChat.parseOpen(json))
        assertNull(YtLiveChat.parseOpen("""{"contents":{}}"""))
    }

    @Test
    fun readsMessagesAndNextToken() {
        val json = """{"continuationContents":{"liveChatContinuation":{
            "continuations":[{"invalidationContinuationData":{"continuation":"n2","timeoutMs":10000}}],
            "actions":[
              {"addChatItemAction":{"item":{"liveChatTextMessageRenderer":{"id":"1","authorName":{"simpleText":"Ani"},
                "message":{"runs":[{"text":"halo "},{"emoji":{"emojiId":"x","isCustomEmoji":true,"shortcuts":[":wave:"]}}]}}}}},
              {"addChatItemAction":{"item":{"liveChatViewerEngagementMessageRenderer":{"id":"2"}}}},
              {"addChatItemAction":{"item":{"liveChatPaidMessageRenderer":{"id":"3","authorName":{"simpleText":"Budi"},
                "purchaseAmountText":{"simpleText":"Rp10.000"}}}}}
            ]}}}"""
        val page = YtLiveChat.parsePage(json)
        assertEquals("n2", page.continuation)
        assertEquals(8_000L, page.waitMs)
        assertEquals(listOf("halo :wave:", ""), page.lines.map { it.text })
        assertEquals("Rp10.000", page.lines[1].amount)
    }

    @Test
    fun endedChatHasNoToken() {
        assertNull(YtLiveChat.parsePage("{}").continuation)
    }
}
