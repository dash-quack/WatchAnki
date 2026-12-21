package com.watchanki.shared.protocol

object WearDataPaths {
    const val DECKS = "/watchanki/decks"
    const val QUEUE = "/watchanki/queue"
    const val REVIEW = "/watchanki/review"
    const val UNDO = "/watchanki/undo"
    const val REQUEST_SYNC = "/watchanki/request_sync"
    const val AUTH_TRANSFER = "/watchanki/auth_transfer"
    const val MEDIA_PREFIX = "/watchanki/media/"

    const val KEY_PAYLOAD_JSON = "payload_json"
    const val KEY_SYNCED_AT = "synced_at_ms"

    const val CAPABILITY_WEAR_APP = "watchanki_wear_app"
    const val CAPABILITY_MOBILE_APP = "watchanki_mobile_app"

    fun mediaPath(filename: String): String = "$MEDIA_PREFIX$filename"
}
