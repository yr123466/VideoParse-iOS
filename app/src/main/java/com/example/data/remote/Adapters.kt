package com.example.data.remote

import com.example.data.model.AuthorInfo
import com.example.data.model.LivePhotoItem
import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.ToJson

/** author 字段可能是 String（旧格式：作者昵称）或 Object（{name, id, avatar}） */
class AuthorDataAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): AuthorInfo? {
        return when (reader.peek()) {
            JsonReader.Token.STRING -> AuthorInfo(name = reader.nextString(), id = "", avatar = "")
            JsonReader.Token.BEGIN_OBJECT -> {
                var name = ""
                var id = ""
                var avatar = ""
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "name" -> if (reader.peek() != JsonReader.Token.NULL) name = reader.nextString() else reader.skipValue()
                        "id" -> if (reader.peek() != JsonReader.Token.NULL) id = reader.nextString() else reader.skipValue()
                        "avatar" -> if (reader.peek() != JsonReader.Token.NULL) avatar = reader.nextString() else reader.skipValue()
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                AuthorInfo(name = name, id = id, avatar = avatar)
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: AuthorInfo?) {
        if (value == null) {
            writer.nullValue()
        } else {
            writer.beginObject()
            writer.name("name").value(value.name)
            writer.name("id").value(value.id)
            writer.name("avatar").value(value.avatar)
            writer.endObject()
        }
    }
}

/** 抖音媒体地址统一容器：字符串直链或 {url_list: [...]} 对象 */
class DouyinUrlListAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): DouyinUrlList? {
        return when (reader.peek()) {
            JsonReader.Token.STRING -> DouyinUrlList(listOf(reader.nextString()))
            JsonReader.Token.BEGIN_OBJECT -> {
                val urls = mutableListOf<String>()
                var width: Int? = null
                var height: Int? = null
                var resEnum: Int? = null
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "url_list" -> readStringArray(reader, urls)
                        "width" -> width = readIntOrNull(reader)
                        "height" -> height = readIntOrNull(reader)
                        "res_enum" -> resEnum = readIntOrNull(reader)
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                DouyinUrlList(urls, width, height, resEnum)
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: DouyinUrlList?) {
        if (value == null) {
            writer.nullValue()
            return
        }
        if (value.urlList != null && value.urlList.size == 1) {
            writer.value(value.urlList[0])
        } else {
            writer.beginObject()
            writer.name("url_list")
            writer.beginArray()
            value.urlList?.forEach { writer.value(it) }
            writer.endArray()
            writer.endObject()
        }
    }

    private fun readIntOrNull(reader: JsonReader): Int? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> {
                reader.skipValue()
                null
            }
            JsonReader.Token.NUMBER -> reader.nextInt()
            JsonReader.Token.STRING -> reader.nextString().toIntOrNull()
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readStringArray(reader: JsonReader, out: MutableList<String>) {
        reader.beginArray()
        while (reader.hasNext()) {
            if (reader.peek() == JsonReader.Token.STRING) {
                out.add(reader.nextString())
            } else {
                reader.skipValue()
            }
        }
        reader.endArray()
    }
}

/** images / live_photo 元素：纯 URL 字符串或 {image, video} 对象，统一读成 LivePhotoItem */
class BugpkMediaAdapter {
    @FromJson
    fun fromJson(reader: JsonReader): LivePhotoItem? {
        val value = reader.readJsonValue() ?: return null
        val media = LivePhotoItem()
        if (value is String) {
            media.image = value
            return media
        }
        if (value is Map<*, *>) {
            media.image = firstString(value, "url", "image", "image_url", "cover", "thumb", "uri")
            media.video = firstString(value, "video", "video_url", "mp4", "videoUrl", "play_addr")
        }
        return media
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: LivePhotoItem?) {
        if (value == null) {
            writer.nullValue()
            return
        }
        writer.beginObject()
        writer.name("url").value(value.image)
        writer.name("video").value(value.video)
        writer.endObject()
    }

    private fun firstString(map: Map<*, *>, vararg keys: String): String? {
        for (key in keys) {
            val value = map[key]
            if (value is String && value.isNotEmpty()) return value
        }
        return null
    }
}

/** 作品列表每项外层包了 {"aweme_detail": {...}}，靠它拆包 */
class UserPostItemAdapter {
    @FromJson
    fun fromJson(reader: JsonReader, detailAdapter: com.squareup.moshi.JsonAdapter<AwemeDetail>): UserPostItem? {
        val raw = reader.readJsonValue()
        if (raw !is Map<*, *>) return null
        val inner = raw["aweme_detail"]
        @Suppress("UNCHECKED_CAST")
        val source = (if (inner is Map<*, *>) inner else raw) as Map<String, Any?>
        val detail = detailAdapter.fromJsonValue(source)
        return UserPostItem(detail)
    }

    @ToJson
    fun toJson(writer: JsonWriter, value: UserPostItem?, detailAdapter: com.squareup.moshi.JsonAdapter<AwemeDetail>) {
        if (value == null) {
            writer.nullValue()
        } else {
            detailAdapter.toJson(writer, value.awemeDetail)
        }
    }
}
