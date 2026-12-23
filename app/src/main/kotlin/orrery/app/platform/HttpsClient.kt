package orrery.app.platform

import java.net.HttpURLConnection
import java.net.URI
import okio.ForwardingSource
import okio.IOException
import okio.Source
import okio.source
import orrery.store.Http

private const val CONNECT_TIMEOUT = 15_000
private const val READ_TIMEOUT = 30_000

object HttpsClient : Http {
    override fun get(url: String): Source {
        require(url.startsWith("https://")) { "not https: $url" }
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT
        connection.readTimeout = READ_TIMEOUT
        // Follows redirects between hosts, as GitHub's downloads need, but never from https to http.
        connection.instanceFollowRedirects = true
        try {
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw IOException("GitHub answered $status")
            return object : ForwardingSource(connection.inputStream.source()) {
                override fun close() {
                    super.close()
                    connection.disconnect()
                }
            }
        } catch (e: IOException) {
            connection.disconnect()
            throw e
        }
    }
}
