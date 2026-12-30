/*
 * Copyright (C) 2014-2026 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
 * Emmanuel Messulam<emmanuelbendavid@gmail.com>, Raymond Lai <airwave209gt at gmail.com> and Contributors.
 *
 * This file is part of Amaze File Manager.
 *
 * Amaze File Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.amaze.filemanager.asynchronous.services.ftp

import android.os.Build.VERSION.SDK_INT
import android.os.Build.VERSION_CODES.M
import android.os.Build.VERSION_CODES.P
import android.os.Build.VERSION_CODES.Q
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.amaze.filemanager.shadows.ShadowMultiDex
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPSClient
import org.apache.ftpserver.ConnectionConfigFactory
import org.apache.ftpserver.FtpServer
import org.apache.ftpserver.FtpServerFactory
import org.apache.ftpserver.ftplet.DefaultFtplet
import org.apache.ftpserver.ftplet.FtpSession
import org.apache.ftpserver.ftplet.Ftplet
import org.apache.ftpserver.ftplet.FtpletResult
import org.apache.ftpserver.listener.Listener
import org.apache.ftpserver.listener.ListenerFactory
import org.apache.ftpserver.ssl.SslConfiguration
import org.apache.ftpserver.usermanager.impl.BaseUser
import org.apache.ftpserver.usermanager.impl.WritePermission
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Security
import java.time.Duration
import java.util.Date
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Test the SSL configuration [FtpService] uses, with a real FTP server and client.
 */
@RunWith(AndroidJUnit4::class)
@Config(shadows = [ShadowMultiDex::class], sdk = [M, P, Q])
class FtpServiceSslTest {
    @get:Rule
    val homeDirectory = TemporaryFolder()

    private lateinit var sslConfiguration: SslConfiguration

    private lateinit var listener: Listener

    private var server: FtpServer? = null

    private val client = FTPSClient(true)

    private val serverSessionClosed = CountDownLatch(1)

    /**
     * Create the SSL configuration, and limit how long the client waits for the server.
     */
    @Before
    fun setUp() {
        client.connectTimeout = TIMEOUT_MILLIS
        client.defaultTimeout = TIMEOUT_MILLIS
        client.setDataTimeout(Duration.ofMillis(TIMEOUT_MILLIS.toLong()))
        sslConfiguration = FtpService.createSslConfiguration(createKeyStore())
    }

    /**
     * Stop the client and server. The server can only clean up the session while it is running, so
     * wait for that first.
     */
    @After
    fun tearDown() {
        try {
            if (client.isConnected) {
                client.disconnect()
                assertTrue(
                    "The server did not close the session",
                    serverSessionClosed.await(TIMEOUT_MILLIS.toLong(), TimeUnit.MILLISECONDS),
                )
            }
        } finally {
            server?.stop()
        }
    }

    /**
     * [javax.net.ssl.SSLEngine] only accepts specific protocol versions, and throws
     * [IllegalArgumentException] for generic names like "TLS".
     */
    @Test
    fun testEnabledProtocolsAcceptedBySslEngine() {
        val expected = if (SDK_INT >= Q) arrayOf(TLS_1_3, TLS_1_2) else arrayOf(TLS_1_2)
        val engine = sslConfiguration.sslContext.createSSLEngine()

        engine.enabledProtocols = sslConfiguration.enabledProtocols

        assertArrayEquals(expected, sslConfiguration.enabledProtocols)
        assertEquals(expected.toSet(), engine.enabledProtocols.toSet())
    }

    /**
     * Test login and encrypted file transfers with a client that only supports TLS 1.2.
     */
    @Test
    fun testTransferOverTls12() {
        verifyTransfer(TLS_1_2)
    }

    /**
     * Test login and encrypted file transfers with a client that only supports TLS 1.3.
     */
    @Test
    @Config(sdk = [Q])
    fun testTransferOverTls13() {
        verifyTransfer(TLS_1_3)
    }

    private fun verifyTransfer(protocol: String) {
        val content = Random.nextBytes(CONTENT_SIZE)
        startServer()
        client.enabledProtocols = arrayOf(protocol)

        client.connect(LOCALHOST, listener.port)
        assertTrue(client.login(USERNAME, "test@example.com"))
        client.execPBSZ(0)
        client.execPROT("P")
        client.enterLocalPassiveMode()
        client.setFileType(FTP.BINARY_FILE_TYPE)
        assertTrue(client.storeFile(FILENAME, ByteArrayInputStream(content)))
        val downloaded = ByteArrayOutputStream()
        assertTrue(client.retrieveFile(FILENAME, downloaded))

        assertArrayEquals(content, File(homeDirectory.root, FILENAME).readBytes())
        assertArrayEquals(content, downloaded.toByteArray())
    }

    /**
     * Create an in-memory keystore with a self-signed certificate. [FtpServerSslKeyStoreProvider]
     * stores its key without a password, which only AndroidKeyStore supports.
     */
    private fun createKeyStore(): KeyStore {
        val keyPair =
            KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val subject = X500Name("CN=ftpserver")
        val now = System.currentTimeMillis()
        val certificate =
            JcaX509CertificateConverter().getCertificate(
                JcaX509v3CertificateBuilder(
                    subject,
                    BigInteger.ONE,
                    Date(now - TimeUnit.DAYS.toMillis(1)),
                    Date(now + TimeUnit.DAYS.toMillis(1)),
                    subject,
                    keyPair.public,
                ).build(JcaContentSignerBuilder("SHA256WithRSA").build(keyPair.private)),
            )
        return KeyStore.getInstance("BKS").apply {
            load(null, null)
            setKeyEntry(
                FtpServerSslKeyStoreProvider.FTPS_CERT_ALIAS,
                keyPair.private,
                null,
                arrayOf(certificate),
            )
        }
    }

    private fun startServer() {
        assumeTrue(
            "Robolectric does not support Android's TLS provider on this platform",
            Security.getProvider("Conscrypt") != null,
        )
        val listenerFactory =
            ListenerFactory().also {
                it.serverAddress = LOCALHOST
                it.port = 0
                it.sslConfiguration = sslConfiguration
                it.isImplicitSsl = true
            }
        server =
            FtpServerFactory().run {
                connectionConfig =
                    ConnectionConfigFactory()
                        .apply { isAnonymousLoginEnabled = true }
                        .createConnectionConfig()
                userManager.save(
                    BaseUser().apply {
                        name = USERNAME
                        homeDirectory = this@FtpServiceSslTest.homeDirectory.root.absolutePath
                        authorities = listOf(WritePermission())
                    },
                )
                ftplets =
                    mutableMapOf<String, Ftplet>(
                        "sessionClosed" to
                            object : DefaultFtplet() {
                                override fun onDisconnect(session: FtpSession): FtpletResult {
                                    serverSessionClosed.countDown()
                                    return FtpletResult.DEFAULT
                                }
                            },
                    )
                addListener(LISTENER_NAME, listenerFactory.createListener())
                listener = getListener(LISTENER_NAME)
                createServer().apply { start() }
            }
    }

    companion object {
        private const val LISTENER_NAME = "default"
        private const val LOCALHOST = "127.0.0.1"
        private const val USERNAME = "anonymous"
        private const val FILENAME = "test.bin"
        private const val CONTENT_SIZE = 100_000
        private const val TIMEOUT_MILLIS = 10_000
        private const val TLS_1_2 = "TLSv1.2"
        private const val TLS_1_3 = "TLSv1.3"
    }
}
