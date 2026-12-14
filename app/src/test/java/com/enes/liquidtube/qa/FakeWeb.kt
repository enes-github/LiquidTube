package com.enes.liquidtube.qa

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.net.URLStreamHandlerFactory

/**
 * The internet, faked for code that uses java.net.URL (updates, lyric translation, usage, the account server): every
 * http(s) connection is answered from [routes] (longest matching URL prefix), and what was sent is kept in [sent].
 * Nothing leaves the machine. Installed once per JVM (each test class has its own JVM).
 */
object FakeWeb {
    class Answer(val code: Int, val body: String, val headers: Map<String, String> = emptyMap(), val throws: Boolean = false)
    class Sent(val url: String, val method: String, val body: String, val headers: Map<String, String>)

    val routes = LinkedHashMap<String, (Sent) -> Answer>()
    val sent = java.util.Collections.synchronizedList(mutableListOf<Sent>())

    @Volatile private var installed = false
    fun install() {
        if (installed) return
        installed = true
        URL.setURLStreamHandlerFactory(URLStreamHandlerFactory { protocol ->
            if (protocol == "http" || protocol == "https") object : URLStreamHandler() {
                override fun openConnection(u: URL): URLConnection = Conn(u)
            } else null
        })
    }

    fun reset() { routes.clear(); sent.clear() }
    fun on(prefix: String, code: Int = 200, body: String = "") { routes[prefix] = { Answer(code, body) } }
    fun failOn(prefix: String) { routes[prefix] = { Answer(0, "", throws = true) } }

    private class Conn(u: URL) : HttpURLConnection(u) {
        private val out = ByteArrayOutputStream()
        private val props = LinkedHashMap<String, String>()
        private var answer: Answer? = null
        override fun connect() { connected = true }
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun setRequestProperty(key: String, value: String) { props[key] = value }
        override fun getRequestProperty(key: String): String? = props[key]
        override fun getOutputStream(): OutputStream { doOutput = true; return out }
        private fun answer(): Answer = answer ?: run {
            val s = Sent(url.toString(), requestMethod, out.toByteArray().decodeToString(), props.toMap())
            sent += s
            val route = routes.entries.filter { url.toString().startsWith(it.key) }.maxByOrNull { it.key.length }
            (route?.value?.invoke(s) ?: Answer(404, "")).also { answer = it }
        }
        override fun getResponseCode(): Int { val a = answer(); if (a.throws) throw java.io.IOException("fake: no route to host"); return a.code }
        override fun getInputStream(): InputStream {
            val a = answer()
            if (a.throws) throw java.io.IOException("fake: no route to host")
            if (a.code >= 400) throw java.io.FileNotFoundException(url.toString())
            return ByteArrayInputStream(a.body.toByteArray())
        }
        override fun getErrorStream(): InputStream? = answer().takeIf { it.code >= 400 }?.let { ByteArrayInputStream(it.body.toByteArray()) }
        override fun getHeaderField(name: String?): String? = answer().headers[name]
        override fun getContentLengthLong(): Long = answer().body.toByteArray().size.toLong()
        override fun getContentLength(): Int = answer().body.toByteArray().size
    }
}
