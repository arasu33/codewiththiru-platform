package com.codewiththiru.security.network

import okhttp3.CertificatePinner
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

class OkHttpCertificatePinningProvider : CertificatePinningProvider {
    private val pins = ConcurrentHashMap<String, CopyOnWriteArraySet<String>>()

    override fun addPin(hostname: String, pin: String) {
        val normalizedHost = hostname.trim()
        val normalizedPin = pin.trim()
        require(normalizedHost.isNotEmpty()) { "Hostname must not be blank" }
        require(normalizedPin.startsWith("sha256/") || normalizedPin.startsWith("sha1/")) {
            "Pin must start with 'sha256/' or 'sha1/'"
        }
        val hostnamePins = pins.computeIfAbsent(normalizedHost) { CopyOnWriteArraySet() }
        hostnamePins.add(normalizedPin)
    }

    override fun checkPins() {
        check(pins.isNotEmpty()) { "No certificate pins configured." }
    }

    /**
     * Builds and attaches the CertificatePinner to the provided OkHttpClient.Builder
     * when at least one pin has been configured.
     */
    fun attachToClient(builder: OkHttpClient.Builder): OkHttpClient.Builder {
        if (pins.isEmpty()) return builder
        val pinnerBuilder = CertificatePinner.Builder()

        for ((hostname, hostPins) in pins) {
            for (pin in hostPins) {
                pinnerBuilder.add(hostname, pin)
            }
        }

        return builder.certificatePinner(pinnerBuilder.build())
    }
}
