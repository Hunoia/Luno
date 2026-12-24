package hunoia.luno.bridge.system

import android.content.ContentUris
import android.content.Context
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Telephony

/**
 * 快速搜索的平台数据源读取（联系人 / 音乐 / 图库 / 文档 / 短信 / 通话）。
 *
 * 平台 ContentResolver 查询统一收口在 `:core:bridge`，`:feature:search` 只做内存索引与展示；
 * 权限由调用方按快照判断，这里不再重复检查，无权限时查询返回空列表。
 */
object QuickSearchStore {

    data class ContactEntry(
        val name: String,
        val number: String,
    )

    data class AudioEntry(
        val title: String,
        val artist: String,
        val contentUri: String,
    )

    data class MediaEntry(
        val name: String,
        val bucket: String,
        val contentUri: String,
        val mime: String,
        val modifiedAtMs: Long,
    )

    data class DocEntry(
        val name: String,
        val contentUri: String,
        val mime: String,
        val sizeBytes: Long,
        val modifiedAtMs: Long,
    )

    data class SmsEntry(
        val address: String,
        val body: String,
        val dateMillis: Long,
    )

    enum class CallType { Incoming, Outgoing, Missed, Rejected, Unknown }

    data class CallEntry(
        val name: String,
        val number: String,
        val type: CallType,
        val dateMillis: Long,
    )

    fun queryContacts(context: Context, limit: Int = 2000): List<ContactEntry> {
        val list = mutableListOf<ContactEntry>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        context.contentResolver.query(
            uri,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && list.size < limit) {
                val name = cursor.getString(nameIdx)?.trim().orEmpty()
                val number = cursor.getString(numIdx)?.trim().orEmpty()
                if (name.isNotEmpty() && number.isNotEmpty()) list += ContactEntry(name, number)
            }
        }
        return list
    }

    fun queryAudio(context: Context, limit: Int = 3000): List<AudioEntry> {
        val list = mutableListOf<AudioEntry>()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
        )
        val sort = "${MediaStore.Audio.Media.TITLE} ASC"
        context.contentResolver.query(uri, projection, null, null, sort)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
            val titleIdx = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            while (cursor.moveToNext() && list.size < limit) {
                val title = cursor.getString(titleIdx)?.trim().orEmpty()
                if (title.isEmpty()) continue
                val contentUri = ContentUris.withAppendedId(uri, cursor.getLong(idIdx)).toString()
                list += AudioEntry(title, cursor.getString(artistIdx)?.trim().orEmpty(), contentUri)
            }
        }
        return list
    }

    fun queryGallery(
        context: Context,
        image: Boolean,
        video: Boolean,
        limit: Int = 5000,
    ): List<MediaEntry> {
        if (!image && !video) return emptyList()
        val list = mutableListOf<MediaEntry>()
        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
        )
        val selection = buildString {
            append("(")
            if (image) append("${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'image/%'")
            if (image && video) append(" OR ")
            if (video) append("${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'video/%'")
            append(")")
        }
        val sort = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        context.contentResolver.query(uri, projection, selection, null, sort)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
            val bucketIdx = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            val modIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
            while (cursor.moveToNext() && list.size < limit) {
                val name = cursor.getString(nameIdx)?.trim().orEmpty()
                if (name.isEmpty()) continue
                val contentUri = ContentUris.withAppendedId(uri, cursor.getLong(idIdx)).toString()
                list += MediaEntry(
                    name = name,
                    bucket = cursor.getString(bucketIdx)?.trim().orEmpty(),
                    contentUri = contentUri,
                    mime = cursor.getString(mimeIdx).orEmpty(),
                    modifiedAtMs = cursor.getLong(modIdx),
                )
            }
        }
        return list
    }

    fun queryDocs(context: Context, limit: Int = 5000): List<DocEntry> {
        val list = mutableListOf<DocEntry>()
        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
        )
        val mt = MediaStore.Files.FileColumns.MIME_TYPE
        val selection = "($mt NOT LIKE 'image/%' AND $mt NOT LIKE 'video/%' AND $mt NOT LIKE 'audio/%')"
        val sort = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        context.contentResolver.query(uri, projection, selection, null, sort)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
            val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
            val modIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
            while (cursor.moveToNext() && list.size < limit) {
                val name = cursor.getString(nameIdx)?.trim().orEmpty()
                if (name.isEmpty()) continue
                val contentUri = ContentUris.withAppendedId(uri, cursor.getLong(idIdx)).toString()
                list += DocEntry(
                    name = name,
                    contentUri = contentUri,
                    mime = cursor.getString(mimeIdx).orEmpty(),
                    sizeBytes = cursor.getLong(sizeIdx),
                    modifiedAtMs = cursor.getLong(modIdx),
                )
            }
        }
        return list
    }

    fun querySms(context: Context, limit: Int = 500): List<SmsEntry> {
        val list = mutableListOf<SmsEntry>()
        val uri = Telephony.Sms.Inbox.CONTENT_URI
        val projection = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        context.contentResolver.query(uri, projection, null, null, "${Telephony.Sms.DATE} DESC")?.use { cursor ->
            val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
            while (cursor.moveToNext() && list.size < limit) {
                val body = cursor.getString(bodyIdx)?.trim().orEmpty()
                if (body.isEmpty()) continue
                list += SmsEntry(
                    address = cursor.getString(addressIdx)?.trim().orEmpty(),
                    body = body,
                    dateMillis = cursor.getLong(dateIdx),
                )
            }
        }
        return list
    }

    fun queryCalls(context: Context, limit: Int = 200): List<CallEntry> {
        val list = mutableListOf<CallEntry>()
        val uri = CallLog.Calls.CONTENT_URI
        val projection = arrayOf(
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
        )
        context.contentResolver.query(uri, projection, null, null, "${CallLog.Calls.DATE} DESC")?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
            val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
            val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
            while (cursor.moveToNext() && list.size < limit) {
                val number = cursor.getString(numIdx)?.trim().orEmpty()
                if (number.isEmpty()) continue
                val type = when (cursor.getInt(typeIdx)) {
                    CallLog.Calls.INCOMING_TYPE -> CallType.Incoming
                    CallLog.Calls.OUTGOING_TYPE -> CallType.Outgoing
                    CallLog.Calls.MISSED_TYPE -> CallType.Missed
                    CallLog.Calls.REJECTED_TYPE -> CallType.Rejected
                    else -> CallType.Unknown
                }
                list += CallEntry(
                    name = cursor.getString(nameIdx)?.trim().orEmpty(),
                    number = number,
                    type = type,
                    dateMillis = cursor.getLong(dateIdx),
                )
            }
        }
        return list
    }
}
