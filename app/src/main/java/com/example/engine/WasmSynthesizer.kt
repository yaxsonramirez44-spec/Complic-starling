package com.example.engine

import java.io.ByteArrayOutputStream
import java.security.MessageDigest

object WasmSynthesizer {

    /**
     * Synthesizes a valid WebAssembly MVP (version 1) binary module containing
     * a linear memory export and exported Horizon/Starling lifecycle hooks:
     * `horizon_init`, `on_tick`, `on_block_break`, `on_item_use`.
     */
    fun synthesizeStarlingWasmModule(
        hasTick: Boolean,
        hasBlockBreak: Boolean,
        hasItemUse: Boolean
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // Magic "\0asm" + Version 1
        out.write(byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00))

        val exports = mutableListOf("horizon_init")
        if (hasTick) exports += "on_tick"
        if (hasBlockBreak) exports += "on_block_break"
        if (hasItemUse) exports += "on_item_use"

        // Section 1: Type section (1 function signature: () -> ())
        writeSection(out, 1) { s ->
            writeUleb128(s, 1) // count = 1
            s.write(0x60)      // func type
            s.write(0x00)      // 0 params
            s.write(0x00)      // 0 results
        }

        // Section 3: Function section (N functions referencing type 0)
        writeSection(out, 3) { s ->
            writeUleb128(s, exports.size)
            repeat(exports.size) { writeUleb128(s, 0) }
        }

        // Section 5: Memory section (1 memory, min 1 page = 64 KiB)
        writeSection(out, 5) { s ->
            writeUleb128(s, 1)
            s.write(0x00) // limits: min only
            writeUleb128(s, 1)
        }

        // Section 7: Export section (memory + each lifecycle hook)
        writeSection(out, 7) { s ->
            writeUleb128(s, exports.size + 1)
            writeString(s, "memory")
            s.write(0x02) // export kind: memory
            writeUleb128(s, 0)

            exports.forEachIndexed { index, name ->
                writeString(s, name)
                s.write(0x00) // export kind: func
                writeUleb128(s, index)
            }
        }

        // Section 10: Code section (each function returns cleanly: 0 locals, end 0x0B)
        writeSection(out, 10) { s ->
            writeUleb128(s, exports.size)
            repeat(exports.size) {
                writeUleb128(s, 2) // body size = 2 bytes
                s.write(0x00)      // 0 local decls
                s.write(0x0B)      // end opcode
            }
        }

        return out.toByteArray()
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun writeSection(target: ByteArrayOutputStream, id: Int, writer: (ByteArrayOutputStream) -> Unit) {
        val body = ByteArrayOutputStream()
        writer(body)
        val payload = body.toByteArray()
        target.write(id)
        writeUleb128(target, payload.size)
        target.write(payload)
    }

    private fun writeString(out: ByteArrayOutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        writeUleb128(out, bytes.size)
        out.write(bytes)
    }

    private fun writeUleb128(out: ByteArrayOutputStream, value: Int) {
        var v = value
        do {
            var b = v and 0x7F
            v = v ushr 7
            if (v != 0) b = b or 0x80
            out.write(b)
        } while (v != 0)
    }
}
