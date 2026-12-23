package orrery.testkit

import okio.Buffer
import okio.ByteString
import okio.IOException
import okio.Source
import orrery.store.Http

/** Canned answers by URL; a URL without one fails as if offline. */
class FakeHttp : Http {
    private val answers = mutableMapOf<String, () -> Source>()
    private val asked = mutableListOf<String>()

    /** Every URL asked for, in order. */
    val requests: List<String> get() = asked

    fun respond(url: String, body: ByteString) {
        answers[url] = { Buffer().write(body) }
    }

    fun fail(url: String, error: IOException) {
        answers[url] = { throw error }
    }

    override fun get(url: String): Source {
        asked += url
        return answers[url]?.invoke() ?: throw IOException("no canned answer for $url")
    }
}
