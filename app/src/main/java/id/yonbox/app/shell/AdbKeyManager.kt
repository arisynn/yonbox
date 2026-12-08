package id.yonbox.app.shell

import android.content.Context
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.conscrypt.Conscrypt
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

class AdbKeyManager(private val appContext: Context) {

    val privateKey: PrivateKey
    val certificate: Certificate

    init {
        ensureSecurityProviders()
        val adbDir = File(appContext.filesDir, "adb").apply { mkdirs() }
        val keyFile = File(adbDir, "yonbox_adb.key")
        val certFile = File(adbDir, "yonbox_adb.crt")

        val loaded = loadExisting(keyFile, certFile)
        if (loaded != null) {
            privateKey = loaded.first
            certificate = loaded.second
        } else {
            val generated = generateAndSave(keyFile, certFile)
            privateKey = generated.first
            certificate = generated.second
        }
    }

    private fun loadExisting(keyFile: File, certFile: File): Pair<PrivateKey, Certificate>? {
        if (!keyFile.exists() || !certFile.exists()) return null
        return runCatching {
            val keySpec = PKCS8EncodedKeySpec(keyFile.readBytes())
            val key = KeyFactory.getInstance("RSA").generatePrivate(keySpec)
            val cert = certFile.inputStream().use {
                CertificateFactory.getInstance("X.509").generateCertificate(it)
            }
            key to cert
        }.getOrNull()
    }

    private fun generateAndSave(keyFile: File, certFile: File): Pair<PrivateKey, Certificate> {
        val keyPairGen = KeyPairGenerator.getInstance("RSA")
        keyPairGen.initialize(2048, SecureRandom())
        val keyPair = keyPairGen.generateKeyPair()

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 24L * 60L * 60L * 1000L)
        val notAfter = Date(now + 20L * 365L * 24L * 60L * 60L * 1000L)
        val subject = X500Name("CN=Yonbox, O=Yonbox, C=ID")
        val serial = BigInteger(64, SecureRandom()).abs().max(BigInteger.ONE)

        val certBuilder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            keyPair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(BouncyCastleProvider())
            .build(keyPair.private)
        val holder = certBuilder.build(signer)
        val cert = JcaX509CertificateConverter()
            .setProvider(BouncyCastleProvider())
            .getCertificate(holder)

        keyFile.writeBytes(keyPair.private.encoded)
        certFile.writeBytes(cert.encoded)
        return keyPair.private to cert
    }

    companion object {
        @Volatile
        private var providersInstalled = false

        fun ensureSecurityProviders() {
            if (providersInstalled) return
            synchronized(this) {
                if (providersInstalled) return
                runCatching {
                    if (Security.getProvider("Conscrypt") == null) {
                        Security.insertProviderAt(Conscrypt.newProvider(), 1)
                    }
                }
                providersInstalled = true
            }
        }
    }
}
