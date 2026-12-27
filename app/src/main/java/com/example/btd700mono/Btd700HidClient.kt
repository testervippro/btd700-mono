package com.example.btd700mono

import android.hardware.usb.*

const val BTD700_VENDOR_ID = 0x3542
const val BTD700_PRODUCT_ID = 0x3001

private const val REPORT_ID: Byte = 0x34
private const val HOST_CMD = 0xFE.toByte()
private const val DONGLE_RSP = 0xFF.toByte()
private const val DONGLE_EVENT = 0xFC.toByte()
private const val HOST_ACK = 0xFD.toByte()
private const val PACKET_SIZE = 64

class Btd700HidClient(private val usbManager: UsbManager) {
    private var connection: UsbDeviceConnection? = null
    private var hidInterface: UsbInterface? = null
    private var inEp: UsbEndpoint? = null

    val isOpen get() = connection != null

    fun findDevice(): UsbDevice? = usbManager.deviceList.values.firstOrNull {
        it.vendorId == BTD700_VENDOR_ID && it.productId == BTD700_PRODUCT_ID
    }

    /** Caller must already hold USB permission for [device]. */
    fun open(device: UsbDevice): Boolean {
        close()
        val conn = usbManager.openDevice(device) ?: return false
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass != UsbConstants.USB_CLASS_HID) continue
            if (!conn.claimInterface(iface, true)) continue

            // The command collection is the one declaring vendor usage page 0xFFA2.
            // It has no OUT endpoint, so reports are sent with HID SET_REPORT.
            val desc = ByteArray(1024)
            val n = conn.controlTransfer(0x81, 0x06, 0x2200, iface.id, desc, desc.size, 500)
            val hex = desc.take(n.coerceAtLeast(0)).joinToString("") { "%02X".format(it) }
            val inp = (0 until iface.endpointCount).map(iface::getEndpoint)
                .firstOrNull { it.direction == UsbConstants.USB_DIR_IN }
            if (inp != null && "06A2FF" in hex) {
                connection = conn
                hidInterface = iface
                inEp = inp
                return true
            }
            conn.releaseInterface(iface)
        }
        conn.close()
        return false
    }

    /** Sends one command and returns the reply data, or null on error/timeout. */
    fun command(cmd: Int, vararg args: Int): ByteArray? {
        val conn = connection ?: return null
        val iface = hidInterface ?: return null
        val inp = inEp ?: return null
        val buf = ByteArray(PACKET_SIZE)

        // Drop unsolicited events still queued from earlier.
        var stale = 0
        while (stale++ < 16) {
            val n = conn.bulkTransfer(inp, buf, buf.size, 10)
            if (n <= 0) break
            acknowledge(buf, n)
        }

        val sent = write(HOST_CMD, cmd.toByte(), args)
        if (sent != PACKET_SIZE) return null

        repeat(10) {
            val n = conn.bulkTransfer(inp, buf, buf.size, 100)
            acknowledge(buf, n)
            if (n >= 4 && buf[0] == REPORT_ID && buf[1] == DONGLE_RSP && buf[2] == cmd.toByte()) {
                val len = (buf[3].toInt() and 0xFF).coerceAtMost(n - 4)
                return buf.copyOfRange(4, 4 + len)
            }
        }
        return null
    }

    /** The dongle expects every event it raises to be acknowledged. */
    private fun acknowledge(buf: ByteArray, length: Int) {
        if (length >= 3 && buf[0] == REPORT_ID && buf[1] == DONGLE_EVENT) {
            write(HOST_ACK, buf[2], intArrayOf())
        }
    }

    private fun write(marker: Byte, id: Byte, args: IntArray): Int {
        val conn = connection ?: return -1
        val iface = hidInterface ?: return -1
        val packet = ByteArray(PACKET_SIZE)
        packet[0] = REPORT_ID
        packet[1] = marker
        packet[2] = id
        packet[3] = args.size.toByte()
        args.forEachIndexed { i, a -> packet[4 + i] = a.toByte() }
        return conn.controlTransfer(
            0x21, 0x09, 0x0200 or REPORT_ID.toInt(), iface.id, packet, packet.size, 500,
        )
    }

    fun close() {
        hidInterface?.let { connection?.releaseInterface(it) }
        connection?.close()
        connection = null
        hidInterface = null
        inEp = null
    }
}
