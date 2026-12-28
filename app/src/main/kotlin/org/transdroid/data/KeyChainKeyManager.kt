/*
 * Copyright 2010-2026 Eric Kok et al.
 *
 * Transdroid is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Transdroid is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Transdroid. If not, see <https://www.gnu.org/licenses/>.
 */
package org.transdroid.data

import android.content.Context
import android.security.KeyChain
import android.security.KeyChainException
import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.X509ExtendedKeyManager
import org.transdroid.errorlog.ErrorLog

/**
 * Presents the Android KeyChain certificate stored under [alias] during a TLS handshake. KeyChain
 * lookups block, which is fine here: handshakes never run on the main thread. When the certificate
 * can't be read (removed, or access not granted on this device) none is sent, and the server's
 * refusal surfaces as a client certificate error.
 */
class KeyChainKeyManager(private val context: Context, private val alias: String) : X509ExtendedKeyManager() {

    override fun chooseClientAlias(keyType: Array<String>?, issuers: Array<Principal>?, socket: Socket?): String = alias

    override fun getCertificateChain(alias: String): Array<X509Certificate>? =
        read { KeyChain.getCertificateChain(context, alias) }

    override fun getPrivateKey(alias: String): PrivateKey? =
        read { KeyChain.getPrivateKey(context, alias) }

    private fun <T> read(lookup: () -> T): T? = try {
        lookup()
    } catch (e: KeyChainException) {
        ErrorLog.log("Tls", "Cannot read the client certificate (${e.javaClass.simpleName})")
        null
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        null
    }

    override fun getClientAliases(keyType: String?, issuers: Array<Principal>?): Array<String> = arrayOf(alias)

    override fun getServerAliases(keyType: String?, issuers: Array<Principal>?): Array<String>? = null

    override fun chooseServerAlias(keyType: String?, issuers: Array<Principal>?, socket: Socket?): String? = null
}
