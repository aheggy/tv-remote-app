package com.aheggy.tvremote.tv

import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

// TVs use "self-signed" certificates: made by the TV itself, not by a company the phone trusts.
// Normal checks would reject them, so for TVs we accept any certificate, but ONLY when we talk to a
// TV's home-network IP. Every caller checks isLocalIp first. Never use these for internet hosts.
val trustTvCertificate = object : X509TrustManager {
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
    override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
}

// A TLS setup that trusts the TV's certificate. keyManagers = our own certificate, when the TV
// wants to know who we are (Google TV); null when it doesn't (LG, Samsung).
fun tvSslContext(keyManagers: Array<KeyManager>? = null): SSLContext =
    SSLContext.getInstance("TLS").apply { init(keyManagers, arrayOf(trustTvCertificate), SecureRandom()) }

// An HTTP / WebSocket client for one TV (LG and Samsung). It only accepts that TV's own IP.
fun localTvHttpClient(ip: String): OkHttpClient {
    require(isLocalIp(ip)) { "Not a home-network address: $ip" }
    return OkHttpClient.Builder()
        .sslSocketFactory(tvSslContext().socketFactory, trustTvCertificate)
        .hostnameVerifier { host, _ -> host == ip && isLocalIp(host) }
        .connectTimeout(4, TimeUnit.SECONDS)
        // A small "are you there?" every 15 s. If the TV stops answering (unplugged, Wi-Fi gone),
        // the socket fails and the driver reports a drop, instead of waiting for the next key press.
        .pingInterval(15, TimeUnit.SECONDS)
        .build()
}
