package com.admiral456.purecast.webos

data class WebOsTv(
    val host: String
) {
    val id: String get() = host
    val displayName: String get() = "LG webOS TV"
}
