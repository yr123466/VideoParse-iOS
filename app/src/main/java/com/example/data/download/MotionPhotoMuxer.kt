package com.example.data.download

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/**
 * 把「静态封面 JPEG + 短视频 MP4」封装为系统相册可识别的动态照片（Google Motion Photo）。
 *
 * 结构：JPEG（SOI…EOI）尾部按字节追加 MP4；JPEG 内插入一段 XMP APP1，写入
 * GCamera:MotionPhoto / Container:Directory 等标准字段，并额外补小米旧版读取器用的
 * MicroVideo 字段，兼容 Google Photos 与小米/澎湃 OS 相册。
 */
object MotionPhotoMuxer {

    private val XMP_NAMESPACE = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII)

    /** 只含图片与元数据的头部；调用方随后把视频字节流式追加到输出流。 */
    fun buildHeader(jpegBytes: ByteArray, videoLength: Long): ByteArray {
        val jpeg = ensureJpeg(jpegBytes)
        val eoiEnd = findEoiEnd(jpeg)
        val xmpSegment = buildXmpSegment(buildXmp(videoLength))
        val exifPrefix = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII)

        val segments = mutableListOf<Pair<Int, Int>>()
        var hasExif = false
        var pos = 2
        while (pos + 4 <= eoiEnd) {
            if (jpeg[pos] != 0xFF.toByte()) break
            val marker = jpeg[pos + 1].toInt() and 0xFF
            if (marker !in 0xE0..0xEF && marker != 0xFE) break
            val segLen = ((jpeg[pos + 2].toInt() and 0xFF) shl 8) or (jpeg[pos + 3].toInt() and 0xFF)
            val segEnd = pos + 2 + segLen
            if (segLen < 2 || segEnd > eoiEnd) break
            segments.add(pos to segEnd)
            if (marker == 0xE1 && startsWith(jpeg, pos + 4, exifPrefix)) hasExif = true
            pos = segEnd
        }

        val out = ByteArrayOutputStream(jpeg.size + xmpSegment.size + 128)
        out.write(jpeg, 0, 2) // SOI
        var idx = 0
        // 首段若是 APP0(JFIF)，保持在最前
        if (segments.isNotEmpty()) {
            val (s, e) = segments[0]
            if ((jpeg[s + 1].toInt() and 0xFF) == 0xE0) {
                out.write(jpeg, s, e - s)
                idx = 1
            }
        }
        // 小米/澎湃 OS 相册读 Exif 0x8897=1 识别动态照片；源图没有 Exif 时补一份最小 Exif
        if (!hasExif) out.write(buildXiaomiExifSegment())
        while (idx < segments.size) {
            val (s, e) = segments[idx]
            val marker = jpeg[s + 1].toInt() and 0xFF
            val oldXmp = marker == 0xE1 && startsWith(jpeg, s + 4, XMP_NAMESPACE)
            if (!oldXmp) out.write(jpeg, s, e - s)
            idx++
        }
        out.write(xmpSegment)
        out.write(jpeg, pos, eoiEnd - pos)
        return out.toByteArray()
    }

    /** 一次性合成（图片 + 视频字节）。 */
    fun mux(jpegBytes: ByteArray, videoBytes: ByteArray): ByteArray {
        val header = buildHeader(jpegBytes, videoBytes.size.toLong())
        val out = ByteArray(header.size + videoBytes.size)
        System.arraycopy(header, 0, out, 0, header.size)
        System.arraycopy(videoBytes, 0, out, header.size, videoBytes.size)
        return out
    }

    private fun ensureJpeg(bytes: ByteArray): ByteArray {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return bytes
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalArgumentException("封面不是有效的图片")
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun startsWith(data: ByteArray, offset: Int, prefix: ByteArray): Boolean {
        if (offset < 0 || offset + prefix.size > data.size) return false
        for (i in prefix.indices) {
            if (data[offset + i] != prefix[i]) return false
        }
        return true
    }

    /** 最小 Exif：IFD0 里只有一个小米私有 Tag 0x8897 (BYTE) = 1 */
    private fun buildXiaomiExifSegment(): ByteArray {
        val tiff = byteArrayOf(
            'I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0x00, 0x08, 0x00, 0x00, 0x00,
            0x01, 0x00,
            0x97.toByte(), 0x88.toByte(),
            0x01, 0x00,
            0x01, 0x00, 0x00, 0x00,
            0x01, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00
        )
        val exifHeader = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII)
        val payload = exifHeader.size + tiff.size
        val len = payload + 2
        val seg = ByteArray(2 + len)
        seg[0] = 0xFF.toByte()
        seg[1] = 0xE1.toByte()
        seg[2] = ((len ushr 8) and 0xFF).toByte()
        seg[3] = (len and 0xFF).toByte()
        System.arraycopy(exifHeader, 0, seg, 4, exifHeader.size)
        System.arraycopy(tiff, 0, seg, 4 + exifHeader.size, tiff.size)
        return seg
    }

    private fun buildXmpSegment(packet: ByteArray): ByteArray {
        val length = 2 + XMP_NAMESPACE.size + packet.size
        require(length <= 0xFFFF) { "XMP 过大" }
        val seg = ByteArray(2 + length)
        seg[0] = 0xFF.toByte()
        seg[1] = 0xE1.toByte()
        seg[2] = ((length ushr 8) and 0xFF).toByte()
        seg[3] = (length and 0xFF).toByte()
        System.arraycopy(XMP_NAMESPACE, 0, seg, 4, XMP_NAMESPACE.size)
        System.arraycopy(packet, 0, seg, 4 + XMP_NAMESPACE.size, packet.size)
        return seg
    }

    private fun buildXmp(videoLength: Long): ByteArray {
        val xml = "<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n" +
            "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\" x:xmptk=\"VideoParseUnified\">\n" +
            " <rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">\n" +
            "  <rdf:Description rdf:about=\"\"\n" +
            "    xmlns:GCamera=\"http://ns.google.com/photos/1.0/camera/\"\n" +
            "    xmlns:Container=\"http://ns.google.com/photos/1.0/container/\"\n" +
            "    xmlns:Item=\"http://ns.google.com/photos/1.0/container/item/\"\n" +
            "    GCamera:MotionPhoto=\"1\"\n" +
            "    GCamera:MotionPhotoVersion=\"1\"\n" +
            "    GCamera:MotionPhotoPresentationTimestampUs=\"0\"\n" +
            "    GCamera:MicroVideo=\"1\"\n" +
            "    GCamera:MicroVideoVersion=\"1\"\n" +
            "    GCamera:MicroVideoOffset=\"$videoLength\"\n" +
            "    GCamera:MotionPhotoVideoOffset=\"$videoLength\">\n" +
            "   <Container:Directory>\n" +
            "    <rdf:Seq>\n" +
            "     <rdf:li rdf:parseType=\"Resource\">\n" +
            "      <Container:Item Item:Mime=\"image/jpeg\" Item:Semantic=\"Primary\" Item:Length=\"0\" Item:Padding=\"0\"/>\n" +
            "     </rdf:li>\n" +
            "     <rdf:li rdf:parseType=\"Resource\">\n" +
            "      <Container:Item Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" Item:Length=\"$videoLength\" Item:Padding=\"0\"/>\n" +
            "     </rdf:li>\n" +
            "    </rdf:Seq>\n" +
            "   </Container:Directory>\n" +
            "  </rdf:Description>\n" +
            " </rdf:RDF>\n" +
            "</x:xmpmeta>\n" +
            "<?xpacket end=\"w\"?>"
        return xml.toByteArray(Charsets.UTF_8)
    }

    /** 找到 JPEG 真正 EOI（FFD9）之后的位置；忽略尾部已有的追加数据。 */
    private fun findEoiEnd(jpeg: ByteArray): Int {
        val n = jpeg.size
        var pos = 2
        while (pos + 1 < n) {
            if (jpeg[pos] != 0xFF.toByte()) {
                pos++
                continue
            }
            var p = pos + 1
            var marker = jpeg[p].toInt() and 0xFF
            while (marker == 0xFF && p + 1 < n) {
                p++
                marker = jpeg[p].toInt() and 0xFF
            }
            if (marker == 0xD9) return p + 1
            if (marker == 0x01 || marker == 0xD8 || marker in 0xD0..0xD7) {
                pos = p + 1
                continue
            }
            if (p + 2 >= n) break
            val len = ((jpeg[p + 1].toInt() and 0xFF) shl 8) or (jpeg[p + 2].toInt() and 0xFF)
            if (len < 2) break
            if (marker == 0xDA) {
                // SOS 后是熵编码数据：跳过字节填充（FF00）与 RST，直到遇到 EOI
                var i = p + 1 + len
                while (i + 1 < n) {
                    if (jpeg[i] == 0xFF.toByte()) {
                        val m = jpeg[i + 1].toInt() and 0xFF
                        when {
                            m == 0x00 -> i += 2
                            m == 0xFF -> i += 1
                            m == 0xD9 -> return i + 2
                            else -> i += 2
                        }
                    } else {
                        i++
                    }
                }
                return n
            }
            pos = p + 1 + len
        }
        return n
    }
}
