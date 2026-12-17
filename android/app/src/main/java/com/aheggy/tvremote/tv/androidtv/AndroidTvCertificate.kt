package com.aheggy.tvremote.tv.androidtv

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Date
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager
import javax.security.auth.x500.X500Principal

// Our app's own certificate for Google TV: our "ID card".
// Google TV remembers the certificate it paired with. Next time we show the same one, it lets us in with no code.
//
// The Android Keystore makes the key and keeps it: the private key never leaves the phone's secure storage,
// even this app can't read it out, only use it. One certificate for the whole app, for every Google TV.
object AndroidTvCertificate {
    private const val ALIAS = "androidtv_remote_client"
    private const val KEYSTORE = "AndroidKeyStore"

    private fun keyStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    // Makes the key and certificate the first time. Later calls find the saved one.
    @Synchronized
    private fun ensureCreated(): KeyStore {
        val store = keyStore()
        if (store.containsAlias(ALIAS)) return store
        val now = System.currentTimeMillis()
        val day = 24L * 60 * 60 * 1000
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE)
        generator.initialize(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                .setKeySize(2048)                              // RSA 2048, what Google TV expects
                // TLS signs with these. NONE + PKCS1 is for older TLS, PSS for TLS 1.3.
                .setDigests(
                    KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512,
                )
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1, KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                // The Keystore writes a self-signed certificate for the key with these details.
                .setCertificateSubject(X500Principal("CN=Steady Remote"))
                .setCertificateSerialNumber(BigInteger.valueOf(1000))
                .setCertificateNotBefore(Date(now - day))      // a day back, in case the TV's clock is a bit behind
                .setCertificateNotAfter(Date(now + 20 * 365 * day))
                .build()
        )
        generator.generateKeyPair()
        return store
    }

    // Our public key, needed to work out the pairing secret.
    fun publicKey(): RSAPublicKey = ensureCreated().getCertificate(ALIAS).publicKey as RSAPublicKey

    // Hands our certificate to TLS when the TV asks "who are you?".
    fun keyManagers(): Array<KeyManager> {
        val store = ensureCreated()
        val key = store.getKey(ALIAS, null) as PrivateKey
        val chain = store.getCertificateChain(ALIAS).map { it as X509Certificate }.toTypedArray()
        return arrayOf(OneCertificateKeyManager(key, chain))
    }

    // Always answers with our one certificate.
    private class OneCertificateKeyManager(
        private val key: PrivateKey,
        private val chain: Array<X509Certificate>,
    ) : X509ExtendedKeyManager() {
        override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = ALIAS
        override fun chooseEngineClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, engine: SSLEngine?) = ALIAS
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) = arrayOf(ALIAS)
        override fun getCertificateChain(alias: String?) = chain
        override fun getPrivateKey(alias: String?) = key
        // We are never the server.
        override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: Socket?): String? = null
        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? = null
    }
}
