package com.zenguard.counter

object VolumeKeys {
    // Set by the counter screen while volume counting is on; null otherwise.
    var handler: (() -> Unit)? = null
}