package net.prototux.aare.adb

import android.content.Context
import android.os.Build
import android.sun.security.x509.AlgorithmId
import android.sun.security.x509.CertificateAlgorithmId
import android.sun.security.x509.CertificateExtensions
import android.sun.security.x509.CertificateIssuerName
import android.sun.security.x509.CertificateSerialNumber
import android.sun.security.x509.CertificateSubjectName
import android.sun.security.x509.CertificateValidity
import android.sun.security.x509.CertificateVersion
import android.sun.security.x509.CertificateX509Key
import android.sun.security.x509.KeyIdentifier
import android.sun.security.x509.PrivateKeyUsageExtension
import android.sun.security.x509.SubjectKeyIdentifierExtension
import android.sun.security.x509.X500Name
import android.sun.security.x509.X509CertImpl
import android.sun.security.x509.X509CertInfo
import android.util.Base64
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.File
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.Random

/**
 * AARE's own ADB identity and connection: one RSA key and a long-lived self-signed certificate,
 * made once and kept in the app's private files. Wireless debugging remembers the key after the
 * one-time pairing, so later connections need no code. Based on the example app of libadb-android
 * (dual GPL-3.0-or-later / Apache-2.0).
 */
internal class AdbKeys private constructor(context: Context) : AbsAdbConnectionManager() {
    private val adbKey: PrivateKey
    private val adbCert: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        val keyFile = File(context.filesDir, KEY_FILE)
        val certFile = File(context.filesDir, CERT_FILE)
        var key = runCatching { readKey(keyFile) }.getOrNull()
        var cert = runCatching { readCert(certFile) }.getOrNull()
        if (key == null || cert == null) {
            val generator = KeyPairGenerator.getInstance("RSA")
            generator.initialize(2048, SecureRandom())
            val pair = generator.generateKeyPair()
            key = pair.private
            cert = makeCert(pair.public, key)
            keyFile.writeBytes(key.encoded)
            certFile.writeText(
                "-----BEGIN CERTIFICATE-----\n" + Base64.encodeToString(cert.encoded, Base64.DEFAULT) + "-----END CERTIFICATE-----\n",
            )
        }
        adbKey = checkNotNull(key)
        adbCert = checkNotNull(cert)
    }

    override fun getPrivateKey(): PrivateKey = adbKey

    override fun getCertificate(): Certificate = adbCert

    override fun getDeviceName(): String = "ChinaAutoLinkPro"

    private fun makeCert(publicKey: java.security.PublicKey, privateKey: PrivateKey): Certificate {
        val algorithm = "SHA512withRSA"
        val notBefore = Date()
        val notAfter = Date(System.currentTimeMillis() + THIRTY_YEARS_MS)
        val subject = X500Name("CN=ChinaAuto Link Pro")
        val extensions = CertificateExtensions()
        extensions.set("SubjectKeyIdentifier", SubjectKeyIdentifierExtension(KeyIdentifier(publicKey).identifier))
        extensions.set("PrivateKeyUsage", PrivateKeyUsageExtension(notBefore, notAfter))
        val info = X509CertInfo()
        info.set("version", CertificateVersion(2))
        info.set("serialNumber", CertificateSerialNumber(Random().nextInt() and Int.MAX_VALUE))
        info.set("algorithmID", CertificateAlgorithmId(AlgorithmId.get(algorithm)))
        info.set("subject", CertificateSubjectName(subject))
        info.set("key", CertificateX509Key(publicKey))
        info.set("validity", CertificateValidity(notBefore, notAfter))
        info.set("issuer", CertificateIssuerName(subject))
        info.set("extensions", extensions)
        val cert = X509CertImpl(info)
        cert.sign(privateKey, algorithm)
        return cert
    }

    companion object {
        private const val KEY_FILE = "adb_private.key"
        private const val CERT_FILE = "adb_cert.pem"
        private const val THIRTY_YEARS_MS = 30L * 365 * 24 * 3600 * 1000

        @Volatile private var instance: AdbKeys? = null

        fun get(context: Context): AdbKeys = instance ?: synchronized(this) {
            instance ?: AdbKeys(context.applicationContext).also { instance = it }
        }

        private fun readKey(file: File): PrivateKey? {
            if (!file.exists()) return null
            return KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(file.readBytes()))
        }

        private fun readCert(file: File): Certificate? {
            if (!file.exists()) return null
            return file.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) }
        }
    }
}
