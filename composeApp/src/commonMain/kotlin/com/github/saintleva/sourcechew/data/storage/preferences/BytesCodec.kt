package com.github.saintleva.sourcechew.data.storage.preferences


interface BytesCodec<T> {
    fun encode(value: T): ByteArray
    fun decode(bytes: ByteArray): T
}