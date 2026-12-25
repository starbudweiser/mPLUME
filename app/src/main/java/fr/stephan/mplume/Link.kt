package fr.stephan.mplume

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.ParcelUuid
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Flux de trames (longueur sur 4 octets + contenu), par le Wi-Fi ou le Bluetooth. */
interface Pipe : Closeable {
    val via: String
    fun send(frame: ByteArray)
    fun receive(timeoutMs: Long): ByteArray
}

private class TcpPipe(host: InetAddress, port: Int) : Pipe {
    override val via = "wifi"
    private val socket = Socket().apply { connect(InetSocketAddress(host, port), 2500) }
    private val out = DataOutputStream(socket.getOutputStream().buffered())
    private val input = DataInputStream(socket.getInputStream())
    override fun send(frame: ByteArray) { out.writeInt(frame.size); out.write(frame); out.flush() }
    override fun receive(timeoutMs: Long): ByteArray {
        socket.soTimeout = timeoutMs.toInt()
        val n = input.readInt(); require(n in 1..40_000_000)
        return ByteArray(n).also { input.readFully(it) }
    }
    override fun close() = socket.close()
}

/** Bluetooth basse consommation : la tablette écrit, le Mac répond par notifications. */
@SuppressLint("MissingPermission")
private class BlePipe(ctx: Context, device: BluetoothDevice) : Pipe {
    override val via = "bluetooth"
    private val ready = CountDownLatch(1)
    private val wrote = LinkedBlockingQueue<Int>()
    private val frames = LinkedBlockingQueue<ByteArray>()
    private val buffer = ByteArrayOutputStream()
    private var mtu = 23
    private var rx: BluetoothGattCharacteristic? = null
    private var failed: String? = null
    private val gatt: BluetoothGatt

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) {
            if (state == BluetoothProfile.STATE_CONNECTED) g.requestMtu(517)
            else { failed = "déconnecté"; ready.countDown(); frames.offer(ByteArray(0)) }
        }
        override fun onMtuChanged(g: BluetoothGatt, value: Int, status: Int) { mtu = value; g.discoverServices() }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val service = g.getService(Link.BLE_SERVICE)
            val tx = service?.getCharacteristic(Link.BLE_TX)
            rx = service?.getCharacteristic(Link.BLE_RX)
            if (tx == null || rx == null) { failed = "service absent"; ready.countDown(); return }
            g.setCharacteristicNotification(tx, true)
            val cccd = tx.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            else @Suppress("DEPRECATION") { cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(cccd) }
        }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { ready.countDown() }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { wrote.offer(status) }
        @Deprecated("Android < 13") override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION") chunk(c.value)
        }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = chunk(value)
    }

    private fun chunk(b: ByteArray) = synchronized(buffer) {
        buffer.write(b)
        var all = buffer.toByteArray()
        while (all.size >= 4) {
            val n = ((all[0].toInt() and 0xFF) shl 24) or ((all[1].toInt() and 0xFF) shl 16) or ((all[2].toInt() and 0xFF) shl 8) or (all[3].toInt() and 0xFF)
            if (all.size < 4 + n) break
            frames.offer(all.copyOfRange(4, 4 + n)); all = all.copyOfRange(4 + n, all.size)
        }
        buffer.reset(); buffer.write(all)
    }

    init {
        gatt = device.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (!ready.await(15, TimeUnit.SECONDS) || failed != null) { gatt.close(); throw java.io.IOException("Bluetooth : ${failed ?: "délai dépassé"}") }
    }

    var onProgress: (Long) -> Unit = {}

    override fun send(frame: ByteArray) {
        val all = ByteArray(4 + frame.size)
        for (k in 0 until 4) all[k] = (frame.size shr (24 - 8 * k)).toByte()
        frame.copyInto(all, 4)
        val step = (mtu - 3).coerceIn(20, 512)   // 512 : taille maximale d'une valeur Bluetooth
        var at = 0
        val c = rx!!
        while (at < all.size) {
            val part = all.copyOfRange(at, minOf(all.size, at + step))
            var ok = false
            for (attempt in 0 until 50) {
                ok = if (Build.VERSION.SDK_INT >= 33) gatt.writeCharacteristic(c, part, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == 0
                else @Suppress("DEPRECATION") { c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE; c.value = part; gatt.writeCharacteristic(c) }
                if (ok) break
                Thread.sleep(20)
            }
            if (!ok || wrote.poll(5, TimeUnit.SECONDS) == null) throw java.io.IOException("Bluetooth : écriture refusée")
            at += part.size; onProgress(at.toLong())
        }
    }

    override fun receive(timeoutMs: Long): ByteArray {
        val f = frames.poll(timeoutMs, TimeUnit.MILLISECONDS) ?: throw java.io.IOException("Bluetooth : pas de réponse")
        if (f.isEmpty()) throw java.io.IOException("Bluetooth : ${failed ?: "déconnecté"}")
        return f
    }

    override fun close() { runCatching { gatt.disconnect() }; gatt.close() }
}

/**
 * Envoi de l'écriture à mFONTS sur le Mac : Wi-Fi local d'abord, Bluetooth sinon.
 * Jumelage une fois par code à 4 chiffres (voir dev/docs/liaison-mac.md), puis échanges chiffrés en AES-GCM.
 */
object Link {
    const val PORT = 47931
    val BLE_SERVICE: UUID = UUID.fromString("6d504c55-4d45-4c49-4e4b-000000000001")
    val BLE_RX: UUID = UUID.fromString("6d504c55-4d45-4c49-4e4b-000000000002")
    val BLE_TX: UUID = UUID.fromString("6d504c55-4d45-4c49-4e4b-000000000003")

    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, "liaison.json")

    class Paired(val id: String, val key: ByteArray, val mac: String)

    fun paired(ctx: Context): Paired? = runCatching {
        val o = JSONObject(file(ctx).readText())
        Paired(o.getString("id"), Base64.decode(o.getString("key"), Base64.NO_WRAP), o.getString("mac"))
    }.getOrNull()?.takeIf { it.key.size == 32 }

    /** Oublie le Mac et change l'identité de la tablette : un nouveau jumelage repart de zéro des deux côtés. */
    fun forget(ctx: Context) {
        file(ctx).writeText("{}")
        ctx.getSharedPreferences("mplume", Context.MODE_PRIVATE).edit().remove("tablet").remove("macHost").apply()
    }

    private fun tabletId(ctx: Context): String {
        val p = ctx.getSharedPreferences("mplume", Context.MODE_PRIVATE)
        return p.getString("tablet", null) ?: UUID.randomUUID().toString().also { p.edit().putString("tablet", it).apply() }
    }

    // ---------------- Trouver le Mac ----------------

    /** Wi-Fi (Bonjour) d'abord ; Bluetooth si [ble] et si le Mac n'est pas sur le réseau. */
    fun open(ctx: Context, ble: Boolean, status: (String) -> Unit): Pipe {
        status("wifi")
        // Dernière adresse où le Mac a répondu : la plus rapide ; Bonjour sinon (il change d'adresse).
        val prefs = ctx.getSharedPreferences("mplume", Context.MODE_PRIVATE)
        prefs.getString("macHost", null)?.let { h -> runCatching { return TcpPipe(InetAddress.getByName(h), PORT) } }
        for (attempt in 0 until 2) findWifi(ctx)?.let { host ->
            runCatching { TcpPipe(host, PORT) }.getOrNull()?.let { prefs.edit().putString("macHost", host.hostAddress).apply(); return it }
        }
        if (!ble) error("wifi")
        status("bluetooth")
        val device = findBle(ctx) ?: error("introuvable")
        return BlePipe(ctx, device)
    }

    /** Android refuse souvent une connexion Bluetooth juste après la précédente : jusqu'à 4 essais espacés. */
    fun openBle(ctx: Context): Pipe {
        val device = findBle(ctx) ?: error("introuvable")
        var last: Throwable? = null
        for (attempt in 0 until 4) {
            runCatching { return BlePipe(ctx, device) }.onFailure { last = it }
            Thread.sleep(800L + 700L * attempt)
        }
        throw last ?: IllegalStateException("Bluetooth")
    }

    @Suppress("DEPRECATION")
    private fun findWifi(ctx: Context): InetAddress? {
        val nsd = ctx.getSystemService(NsdManager::class.java) ?: return null
        val done = CountDownLatch(1)
        var found: InetAddress? = null
        var resolving = false
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(s: NsdServiceInfo) {
                if (resolving) return
                resolving = true
                nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onServiceResolved(info: NsdServiceInfo) { found = info.host; done.countDown() }
                    override fun onResolveFailed(info: NsdServiceInfo, error: Int) { resolving = false }
                })
            }
            override fun onServiceLost(s: NsdServiceInfo) {}
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) { done.countDown() }
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
        }
        return runCatching {
            nsd.discoverServices("_mplume._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
            done.await(6, TimeUnit.SECONDS)
            runCatching { nsd.stopServiceDiscovery(listener) }
            found
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun findBle(ctx: Context): BluetoothDevice? {
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        if (!adapter.isEnabled) error("bluetooth-off")
        val scanner = adapter.bluetoothLeScanner ?: return null
        val done = CountDownLatch(1)
        var found: BluetoothDevice? = null
        val cb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) { if (found == null) { found = r.device; done.countDown() } }
            override fun onScanFailed(code: Int) { done.countDown() }
        }
        scanner.startScan(listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(BLE_SERVICE)).build()),
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb)
        done.await(10, TimeUnit.SECONDS)
        runCatching { scanner.stopScan(cb) }
        return found
    }

    // ---------------- Chiffrement ----------------

    private fun sha256(vararg parts: ByteArray) = MessageDigest.getInstance("SHA-256").apply { parts.forEach { update(it) } }.digest()

    private fun hmac(key: ByteArray, data: ByteArray) = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

    private fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray): ByteArray = hmac(hmac(salt, ikm), info + byteArrayOf(1))

    fun seal(key: ByteArray, clear: ByteArray): ByteArray {
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce)) }
        return nonce + c.doFinal(clear)
    }

    fun open(key: ByteArray, sealed: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, sealed, 0, 12)) }
        return c.doFinal(sealed, 12, sealed.size - 12)
    }

    private fun json(b: ByteArray) = JSONObject(String(b, Charsets.UTF_8))
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    // ---------------- Jumelage ----------------

    /** Jumelage en cours : le Mac affiche [code] ; la personne le recopie sur la tablette. */
    class Pairing(val pipe: Pipe, val mac: String, val code: String, val key: ByteArray, val id: String)

    fun pairStart(ctx: Context, pipe: Pipe): Pairing {
        val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val pubT = kp.public.encoded
        val nT = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val id = tabletId(ctx)
        pipe.send(JSONObject().put("op", "pair1").put("id", id).put("device", Build.MODEL.replace('_', ' '))
            .put("commit", sha256(pubT, nT).joinToString("") { "%02x".format(it) }).toString().toByteArray())
        val r2 = json(pipe.receive(15000))
        if (r2.optString("reason") == "busy") error("busy")
        require(r2.optString("op") == "pair2") { r2.optString("reason", "refus") }
        val pubM = Base64.decode(r2.getString("pub"), Base64.NO_WRAP); val nM = Base64.decode(r2.getString("nonce"), Base64.NO_WRAP)
        pipe.send(JSONObject().put("op", "pair3").put("pub", b64(pubT)).put("nonce", b64(nT)).toString().toByteArray())
        val r4 = json(pipe.receive(15000))
        require(r4.optString("op") == "pair4") { r4.optString("reason", "refus") }
        val agreement = KeyAgreement.getInstance("ECDH").apply {
            init(kp.private); doPhase(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(pubM)), true)
        }
        val key = hkdf(agreement.generateSecret(), nT + nM, "mPLUME v1".toByteArray())
        val h = sha256(pubT, pubM, nT, nM)
        val n = ((h[0].toLong() and 0xFF) shl 24) or ((h[1].toLong() and 0xFF) shl 16) or ((h[2].toLong() and 0xFF) shl 8) or (h[3].toLong() and 0xFF)
        return Pairing(pipe, r2.optString("name", "Mac"), "%04d".format(n % 10000), key, id)
    }

    /** Faux si le code tapé n'est pas le bon. Sinon attend l'accord donné sur le Mac (2 min au plus) et garde la clé. */
    fun pairFinish(ctx: Context, p: Pairing, typed: String, waiting: () -> Unit): Boolean {
        if (typed.filter { it.isDigit() } != p.code) return false
        p.pipe.send(seal(p.key, JSONObject().put("op", "pair5").toString().toByteArray()))
        waiting()
        val ok = json(open(p.key, p.pipe.receive(130000)))
        if (ok.optString("reason") == "refused") error("refused")
        require(ok.optString("op") == "ok")
        file(ctx).writeText(JSONObject().put("id", p.id).put("key", b64(p.key)).put("mac", ok.optString("name", p.mac)).toString())
        return true
    }

    // ---------------- Envoi ----------------

    /** Envoie le .mplume ; rend le nom du fichier rangé par mFONTS. */
    fun send(ctx: Context, pipe: Pipe, name: String, mplume: ByteArray): String {
        val p = paired(ctx) ?: error("non jumelée")
        val packed = Deflater(9, true).run {
            setInput(mplume); finish()
            val out = ByteArrayOutputStream(); val buf = ByteArray(65536)
            while (!finished()) out.write(buf, 0, deflate(buf)); end(); out.toByteArray()
        }
        pipe.send(JSONObject().put("op", "hello").put("id", p.id).toString().toByteArray())
        pipe.send(seal(p.key, JSONObject().put("op", "send").put("name", name).put("size", mplume.size).toString().toByteArray()))
        // mFONTS ne relève sa limite de taille de trame (64 Ko) qu'après avoir traité l'en-tête :
        // sans cette pause, un fichier plus gros arrive trop tôt et la connexion est coupée.
        Thread.sleep(800)
        val sent = runCatching { pipe.send(seal(p.key, packed)) }
        // Si le Mac a coupé, sa réponse (non jumelée, refus…) est peut-être déjà arrivée : la lire avant d'échouer.
        val raw = runCatching { pipe.receive(if (sent.isSuccess) 180000 else 3000) }.getOrElse { sent.getOrThrow(); throw it }
        val r = runCatching { json(open(p.key, raw)) }.getOrElse { json(raw) }
        if (r.optString("reason") == "unpaired") { forget(ctx); error("unpaired") }
        require(r.optString("op") == "ok") { r.optString("reason", "refus") }
        return r.optString("file")
    }
}
