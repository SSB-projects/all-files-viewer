package com.allview.app.viewers

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ParquetSummary(
    val version: Int,
    val numRows: Long,
    val rowGroupCount: Int,
    val createdBy: String,
    val columns: List<ParquetColumnInfo>
)

data class ParquetColumnInfo(
    val name: String,
    val type: String
)

/**
 * Lightweight, zero-dependency pure-Kotlin Parquet metadata & schema reader.
 * Parses the Parquet magic bytes ("PAR1") and Thrift Compact Protocol FileMetaData footer.
 */
object ParquetReader {
    private val PARQUET_TYPES = mapOf(
        0 to "BOOLEAN",
        1 to "INT32",
        2 to "INT64",
        3 to "INT96",
        4 to "FLOAT",
        5 to "DOUBLE",
        6 to "BYTE_ARRAY (STRING/BINARY)",
        7 to "FIXED_LEN_BYTE_ARRAY"
    )

    fun readMetadata(bytes: ByteArray): ParquetSummary {
        if (bytes.size < 12) throw IllegalArgumentException("File too small to be a valid Parquet file.")
        val header = String(bytes, 0, 4)
        val tailMagic = String(bytes, bytes.size - 4, 4)
        if (header != "PAR1" || tailMagic != "PAR1") {
            throw IllegalArgumentException("Invalid Parquet magic header/footer.")
        }

        val footerLen = ByteBuffer.wrap(bytes, bytes.size - 8, 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .int

        val footerStart = bytes.size - 8 - footerLen
        if (footerStart < 4 || footerLen <= 0) {
            throw IllegalArgumentException("Invalid Parquet footer length: $footerLen")
        }

        val reader = CompactThriftReader(ByteArrayInputStream(bytes, footerStart, footerLen))
        var version = 1
        var numRows = 0L
        var rowGroupCount = 0
        var createdBy = "Unknown"
        val columns = mutableListOf<ParquetColumnInfo>()

        var lastFieldId = 0
        while (true) {
            val headerByte = reader.readByte()
            if (headerByte == 0) break
            val type = headerByte and 0x0F
            val delta = (headerByte ushr 4) and 0x0F
            val fieldId = if (delta == 0) reader.readZigZagInt() else lastFieldId + delta
            lastFieldId = fieldId

            when (fieldId) {
                1 -> version = reader.readZigZagInt() // version
                2 -> { // schema: list<SchemaElement>
                    val (elemType, size) = reader.readListHeader()
                    for (i in 0 until size) {
                        val col = readSchemaElement(reader)
                        if (col != null) columns.add(col)
                    }
                }
                3 -> numRows = reader.readZigZagLong() // num_rows
                4 -> { // row_groups: list<RowGroup>
                    val (elemType, size) = reader.readListHeader()
                    rowGroupCount = size
                    for (i in 0 until size) {
                        reader.skipField(elemType)
                    }
                }
                6 -> createdBy = reader.readString() // created_by
                else -> reader.skipField(type)
            }
        }

        return ParquetSummary(version, numRows, rowGroupCount, createdBy, columns)
    }

    private fun readSchemaElement(reader: CompactThriftReader): ParquetColumnInfo? {
        var name = ""
        var typeId: Int? = null
        var lastFieldId = 0
        while (true) {
            val headerByte = reader.readByte()
            if (headerByte == 0) break
            val type = headerByte and 0x0F
            val delta = (headerByte ushr 4) and 0x0F
            val fieldId = if (delta == 0) reader.readZigZagInt() else lastFieldId + delta
            lastFieldId = fieldId

            when (fieldId) {
                1 -> typeId = reader.readZigZagInt()
                4 -> name = reader.readString()
                else -> reader.skipField(type)
            }
        }
        return if (typeId != null && name.isNotBlank()) {
            ParquetColumnInfo(name, PARQUET_TYPES[typeId] ?: "TYPE_$typeId")
        } else null
    }
}

private class CompactThriftReader(private val input: ByteArrayInputStream) {
    fun readByte(): Int {
        val b = input.read()
        return if (b == -1) 0 else b
    }

    fun readVarInt(): Int {
        var result = 0
        var shift = 0
        while (true) {
            val b = readByte()
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
        }
        return result
    }

    fun readVarLong(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            val b = readByte().toLong()
            result = result or ((b and 0x7FL) shl shift)
            if ((b and 0x80L) == 0L) break
            shift += 7
        }
        return result
    }

    fun readZigZagInt(): Int {
        val n = readVarInt()
        return (n ushr 1) xor -(n and 1)
    }

    fun readZigZagLong(): Long {
        val n = readVarLong()
        return (n ushr 1) xor -(n and 1L)
    }

    fun readString(): String {
        val len = readVarInt()
        if (len <= 0) return ""
        val buf = ByteArray(len)
        input.read(buf)
        return String(buf, Charsets.UTF_8)
    }

    fun readListHeader(): Pair<Int, Int> {
        val b = readByte()
        val sizeNibble = (b ushr 4) and 0x0F
        val elemType = b and 0x0F
        val size = if (sizeNibble == 15) readVarInt() else sizeNibble
        return elemType to size
    }

    fun skipField(type: Int) {
        when (type) {
            1, 2 -> {} // boolean true/false encoded in header
            3 -> readByte() // byte
            4, 5 -> readVarInt() // i16, i32
            6 -> readVarLong() // i64
            7 -> input.skip(8) // double
            8 -> { val len = readVarInt(); input.skip(len.toLong()) } // binary/string
            9, 10 -> { // list / set
                val (elemType, size) = readListHeader()
                for (i in 0 until size) skipField(elemType)
            }
            11 -> { // map
                val size = readVarInt()
                if (size > 0) {
                    val kv = readByte()
                    val kType = (kv ushr 4) and 0x0F
                    val vType = kv and 0x0F
                    for (i in 0 until size) {
                        skipField(kType)
                        skipField(vType)
                    }
                }
            }
            12 -> { // struct
                while (true) {
                    val h = readByte()
                    if (h == 0) break
                    val fType = h and 0x0F
                    val delta = (h ushr 4) and 0x0F
                    if (delta == 0) readZigZagInt()
                    skipField(fType)
                }
            }
        }
    }
}
