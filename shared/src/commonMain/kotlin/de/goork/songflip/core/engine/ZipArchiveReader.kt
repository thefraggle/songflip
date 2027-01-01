package de.goork.songflip.core.engine

/**
 * Dependency-free pure Kotlin ZIP reader (Central Directory + RFC 1951 Raw DEFLATE)
 * with strict size and path-traversal guards for playlist archive imports.
 */
internal object ZipArchiveReader {

    data class ZipEntryData(
        val name: String,
        val bytes: ByteArray
    )

    private const val LOCAL_FILE_HEADER_SIG = 0x04034B50
    private const val CENTRAL_DIR_HEADER_SIG = 0x02014B50
    private const val EOCD_SIG = 0x06054B50

    fun isZipMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        return b0 == 0x50 && b1 == 0x4B && ((b2 == 0x03 && b3 == 0x04) || (b2 == 0x05 && b3 == 0x06))
    }

    fun isSafeEntryName(rawName: String): Boolean {
        val name = rawName.replace('\\', '/').trim()
        if (name.isEmpty() || name.endsWith("/")) return false
        if (name.startsWith("/") || name.startsWith("~")) return false
        val segments = name.split('/')
        if (segments.any { it == ".." || it == "." || it.isEmpty() }) return false
        if (segments.first().equals("__MACOSX", ignoreCase = true)) return false
        if (segments.last().startsWith("._")) return false
        return true
    }

    fun readEntries(
        archiveBytes: ByteArray,
        maxEntries: Int = 100,
        maxEntryUncompressedBytes: Int = 4 * 1024 * 1024,
        maxTotalUncompressedBytes: Int = 12 * 1024 * 1024
    ): List<ZipEntryData> {
        if (!isZipMagic(archiveBytes)) return emptyList()

        val eocdOffset = findEocdOffset(archiveBytes)
        if (eocdOffset >= 0) {
            return readViaCentralDirectory(
                archiveBytes,
                eocdOffset,
                maxEntries,
                maxEntryUncompressedBytes,
                maxTotalUncompressedBytes
            )
        }
        return readViaLocalHeaders(
            archiveBytes,
            maxEntries,
            maxEntryUncompressedBytes,
            maxTotalUncompressedBytes
        )
    }

    private fun readViaCentralDirectory(
        data: ByteArray,
        eocdOffset: Int,
        maxEntries: Int,
        maxEntryBytes: Int,
        maxTotalBytes: Int
    ): List<ZipEntryData> {
        if (eocdOffset + 22 > data.size) return emptyList()
        val totalEntries = u16(data, eocdOffset + 10)
        val cdSize = u32(data, eocdOffset + 12)
        val cdOffset = u32(data, eocdOffset + 16)
        if (cdOffset < 0 || cdSize < 0 || cdOffset + cdSize > data.size) return emptyList()

        val out = mutableListOf<ZipEntryData>()
        var pos = cdOffset
        var totalOut = 0
        var seen = 0

        while (pos + 46 <= cdOffset + cdSize && seen < totalEntries && out.size < maxEntries) {
            if (u32(data, pos) != CENTRAL_DIR_HEADER_SIG) break
            seen++
            val method = u16(data, pos + 10)
            val compSize = u32(data, pos + 20)
            val uncompSize = u32(data, pos + 24)
            val nameLen = u16(data, pos + 28)
            val extraLen = u16(data, pos + 30)
            val commentLen = u16(data, pos + 32)
            val localOffset = u32(data, pos + 42)
            val nameStart = pos + 46
            val nextPos = nameStart + nameLen + extraLen + commentLen
            if (nextPos > data.size) break

            val name = data.decodeToString(nameStart, nameStart + nameLen)
            pos = nextPos

            if (!isSafeEntryName(name)) continue
            if (uncompSize < 0 || uncompSize > maxEntryBytes) continue
            if (totalOut + uncompSize > maxTotalBytes) break
            if (localOffset < 0 || localOffset + 30 > data.size) continue
            if (u32(data, localOffset) != LOCAL_FILE_HEADER_SIG) continue

            val localNameLen = u16(data, localOffset + 26)
            val localExtraLen = u16(data, localOffset + 28)
            val dataStart = localOffset + 30 + localNameLen + localExtraLen
            if (compSize < 0 || dataStart + compSize > data.size) continue

            val payload = decompressEntry(data, dataStart, compSize, method, maxEntryBytes, maxTotalBytes - totalOut)
                ?: continue
            totalOut += payload.size
            out.add(ZipEntryData(name = name, bytes = payload))
        }
        return out
    }

    private fun readViaLocalHeaders(
        data: ByteArray,
        maxEntries: Int,
        maxEntryBytes: Int,
        maxTotalBytes: Int
    ): List<ZipEntryData> {
        val out = mutableListOf<ZipEntryData>()
        var pos = 0
        var totalOut = 0
        while (pos + 30 <= data.size && out.size < maxEntries) {
            if (u32(data, pos) != LOCAL_FILE_HEADER_SIG) break
            val flags = u16(data, pos + 6)
            val method = u16(data, pos + 8)
            val compSize = u32(data, pos + 18)
            val uncompSize = u32(data, pos + 22)
            val nameLen = u16(data, pos + 26)
            val extraLen = u16(data, pos + 28)
            val nameStart = pos + 30
            val dataStart = nameStart + nameLen + extraLen
            if ((flags and 0x0008) != 0 || compSize < 0 || dataStart + compSize > data.size) break

            val name = data.decodeToString(nameStart, nameStart + nameLen)
            pos = dataStart + compSize

            if (!isSafeEntryName(name)) continue
            if (uncompSize < 0 || uncompSize > maxEntryBytes) continue
            if (totalOut + uncompSize > maxTotalBytes) break

            val payload = decompressEntry(data, dataStart, compSize, method, maxEntryBytes, maxTotalBytes - totalOut)
                ?: continue
            totalOut += payload.size
            out.add(ZipEntryData(name = name, bytes = payload))
        }
        return out
    }

    private fun decompressEntry(
        data: ByteArray,
        offset: Int,
        compSize: Int,
        method: Int,
        maxEntryBytes: Int,
        remainingBudget: Int
    ): ByteArray? {
        val limit = minOf(maxEntryBytes, remainingBudget)
        if (limit <= 0) return null
        return when (method) {
            0 -> {
                if (compSize > limit) null else data.copyOfRange(offset, offset + compSize)
            }
            8 -> inflateRawDeflate(data, offset, compSize, limit)
            else -> null
        }
    }

    private fun findEocdOffset(data: ByteArray): Int {
        val minOffset = maxOf(0, data.size - 65_557)
        for (i in (data.size - 22) downTo minOffset) {
            if (u32(data, i) == EOCD_SIG) {
                return i
            }
        }
        return -1
    }

    private fun u16(data: ByteArray, offset: Int): Int {
        return (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun u32(data: ByteArray, offset: Int): Int {
        return (data[offset].toInt() and 0xFF) or
            ((data[offset + 1].toInt() and 0xFF) shl 8) or
            ((data[offset + 2].toInt() and 0xFF) shl 16) or
            ((data[offset + 3].toInt() and 0xFF) shl 24)
    }

    // --- Pure Kotlin RFC 1951 Raw DEFLATE Inflater ---

    private class BitReader(private val data: ByteArray, private val start: Int, length: Int) {
        private val end = start + length
        private var bytePos = start
        private var bitBuf = 0
        private var bitCount = 0

        fun ensureBits(n: Int): Boolean {
            while (bitCount < n) {
                if (bytePos >= end) return false
                bitBuf = bitBuf or ((data[bytePos++].toInt() and 0xFF) shl bitCount)
                bitCount += 8
            }
            return true
        }

        fun readBits(n: Int): Int {
            if (n == 0) return 0
            if (!ensureBits(n)) return -1
            val v = bitBuf and ((1 shl n) - 1)
            bitBuf = bitBuf ushr n
            bitCount -= n
            return v
        }

        fun alignToByte() {
            val drop = bitCount and 7
            bitBuf = bitBuf ushr drop
            bitCount -= drop
        }

        fun readAlignedU16(): Int {
            alignToByte()
            if (bitCount >= 16) {
                val v = bitBuf and 0xFFFF
                bitBuf = bitBuf ushr 16
                bitCount -= 16
                return v
            }
            val b0 = readBits(8)
            val b1 = readBits(8)
            if (b0 < 0 || b1 < 0) return -1
            return b0 or (b1 shl 8)
        }

        fun readAlignedBytes(count: Int, out: MutableList<Byte>, maxOut: Int): Boolean {
            alignToByte()
            var remaining = count
            while (remaining > 0 && bitCount >= 8) {
                if (out.size >= maxOut) return false
                out.add((bitBuf and 0xFF).toByte())
                bitBuf = bitBuf ushr 8
                bitCount -= 8
                remaining--
            }
            if (bytePos + remaining > end || out.size + remaining > maxOut) return false
            for (i in 0 until remaining) {
                out.add(data[bytePos++])
            }
            return true
        }
    }

    private class HuffmanTree(lengths: IntArray) {
        private val maxBits = lengths.maxOrNull()?.coerceAtLeast(1) ?: 1
        private val counts = IntArray(16)
        private val symbols: IntArray
        private val minCode = IntArray(16)
        private val maxCode = IntArray(16) { -1 }
        private val valPtr = IntArray(16)

        init {
            for (len in lengths) {
                if (len in 1..15) counts[len]++
            }
            val offs = IntArray(16)
            var sum = 0
            for (bits in 1..15) {
                offs[bits] = sum
                sum += counts[bits]
            }
            symbols = IntArray(sum)
            for (sym in lengths.indices) {
                val len = lengths[sym]
                if (len in 1..15) {
                    symbols[offs[len]++] = sym
                }
            }
            var code = 0
            var idx = 0
            for (bits in 1..15) {
                val c = counts[bits]
                if (c > 0) {
                    valPtr[bits] = idx
                    minCode[bits] = code
                    maxCode[bits] = code + c - 1
                    idx += c
                    code += c
                }
                code = code shl 1
            }
        }

        fun decode(reader: BitReader): Int {
            var code = 0
            for (bits in 1..maxBits) {
                val bit = reader.readBits(1)
                if (bit < 0) return -1
                code = (code shl 1) or bit
                val max = maxCode[bits]
                if (max >= 0 && code <= max) {
                    val index = valPtr[bits] + (code - minCode[bits])
                    return if (index in symbols.indices) symbols[index] else -1
                }
            }
            return -1
        }
    }

    private val FIXED_LIT_TREE: HuffmanTree by lazy {
        val lengths = IntArray(288)
        for (i in 0..143) lengths[i] = 8
        for (i in 144..255) lengths[i] = 9
        for (i in 256..279) lengths[i] = 7
        for (i in 280..287) lengths[i] = 8
        HuffmanTree(lengths)
    }

    private val FIXED_DIST_TREE: HuffmanTree by lazy {
        HuffmanTree(IntArray(32) { 5 })
    }

    private val LENGTH_BASE = intArrayOf(
        3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31,
        35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258
    )
    private val LENGTH_EXTRA = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2,
        3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0
    )
    private val DIST_BASE = intArrayOf(
        1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193,
        257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577
    )
    private val DIST_EXTRA = intArrayOf(
        0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6,
        7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13
    )
    private val CODE_LENGTH_ORDER = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

    private fun inflateRawDeflate(data: ByteArray, offset: Int, length: Int, maxOutputBytes: Int): ByteArray? {
        if (offset < 0 || length < 0 || offset + length > data.size) return null
        val reader = BitReader(data, offset, length)
        val out = ArrayList<Byte>(minOf(maxOutputBytes, length * 2))

        while (true) {
            val bFinal = reader.readBits(1)
            val bType = reader.readBits(2)
            if (bFinal < 0 || bType < 0) return null

            when (bType) {
                0 -> {
                    val len = reader.readAlignedU16()
                    val nlen = reader.readAlignedU16()
                    if (len < 0 || nlen < 0 || (len xor 0xFFFF) != nlen) return null
                    if (!reader.readAlignedBytes(len, out, maxOutputBytes)) return null
                }
                1, 2 -> {
                    val (litTree, distTree) = if (bType == 1) {
                        FIXED_LIT_TREE to FIXED_DIST_TREE
                    } else {
                        readDynamicTrees(reader) ?: return null
                    }
                    if (!decodeBlock(reader, litTree, distTree, out, maxOutputBytes)) return null
                }
                else -> return null
            }

            if (bFinal == 1) break
        }

        return out.toByteArray()
    }

    private fun readDynamicTrees(reader: BitReader): Pair<HuffmanTree, HuffmanTree>? {
        val hLit = reader.readBits(5) + 257
        val hDist = reader.readBits(5) + 1
        val hCLen = reader.readBits(4) + 4
        if (hLit < 257 || hDist < 1 || hCLen < 4) return null

        val clLengths = IntArray(19)
        for (i in 0 until hCLen) {
            val v = reader.readBits(3)
            if (v < 0) return null
            clLengths[CODE_LENGTH_ORDER[i]] = v
        }
        val clTree = HuffmanTree(clLengths)
        val total = hLit + hDist
        val lengths = IntArray(total)
        var i = 0
        while (i < total) {
            val sym = clTree.decode(reader)
            if (sym < 0) return null
            when {
                sym < 16 -> lengths[i++] = sym
                sym == 16 -> {
                    if (i == 0) return null
                    val rep = reader.readBits(2) + 3
                    if (rep < 3 || i + rep > total) return null
                    val prev = lengths[i - 1]
                    repeat(rep) { lengths[i++] = prev }
                }
                sym == 17 -> {
                    val rep = reader.readBits(3) + 3
                    if (rep < 3 || i + rep > total) return null
                    repeat(rep) { lengths[i++] = 0 }
                }
                sym == 18 -> {
                    val rep = reader.readBits(7) + 11
                    if (rep < 11 || i + rep > total) return null
                    repeat(rep) { lengths[i++] = 0 }
                }
                else -> return null
            }
        }
        return HuffmanTree(lengths.copyOfRange(0, hLit)) to HuffmanTree(lengths.copyOfRange(hLit, total))
    }

    private fun decodeBlock(
        reader: BitReader,
        litTree: HuffmanTree,
        distTree: HuffmanTree,
        out: MutableList<Byte>,
        maxOutputBytes: Int
    ): Boolean {
        while (true) {
            val sym = litTree.decode(reader)
            if (sym < 0) return false
            if (sym < 256) {
                if (out.size >= maxOutputBytes) return false
                out.add(sym.toByte())
            } else if (sym == 256) {
                return true
            } else {
                val lenIdx = sym - 257
                if (lenIdx !in LENGTH_BASE.indices) return false
                val extraLen = reader.readBits(LENGTH_EXTRA[lenIdx])
                if (extraLen < 0) return false
                val matchLen = LENGTH_BASE[lenIdx] + extraLen

                val distSym = distTree.decode(reader)
                if (distSym !in DIST_BASE.indices) return false
                val extraDist = reader.readBits(DIST_EXTRA[distSym])
                if (extraDist < 0) return false
                val dist = DIST_BASE[distSym] + extraDist
                if (dist <= 0 || dist > out.size || out.size + matchLen > maxOutputBytes) return false

                repeat(matchLen) {
                    out.add(out[out.size - dist])
                }
            }
        }
    }
}
