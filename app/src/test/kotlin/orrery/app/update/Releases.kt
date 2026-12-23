package orrery.app.update

import okio.ByteString
import okio.ByteString.Companion.encodeUtf8

val APK: ByteString = "the new version".encodeUtf8()

fun release(versionCode: Int, apk: ByteString = APK, notes: String = "") = Release(
    versionCode = versionCode,
    versionName = "0.$versionCode",
    apk = "orrery.apk",
    sha256 = apk.sha256().hex(),
    size = apk.size.toLong(),
    notes = notes,
)
