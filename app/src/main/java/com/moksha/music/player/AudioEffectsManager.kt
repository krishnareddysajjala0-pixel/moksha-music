package com.moksha.music.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer

enum class EqPreset(val label: String) {
    NORMAL("Normal"),
    DEVOTIONAL("Devotional / Vocal"),
    BASS_BOOST("Bass Boost"),
    ACOUSTIC("Acoustic"),
    TEMPLE("Temple Warmth")
}

/**
 * Attaches Android Equalizer and BassBoost to ExoPlayer's audio session ID.
 */
class AudioEffectsManager {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = 0
    private var currentPreset: EqPreset = EqPreset.NORMAL

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId == 0 || audioSessionId == currentSessionId) return
        release()
        currentSessionId = audioSessionId
        try {
            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            bassBoost = BassBoost(0, audioSessionId).apply { enabled = true }
            applyPreset(currentPreset)
        } catch (_: Exception) {
            // Some emulators/devices do not support audiofx; fail gracefully.
        }
    }

    fun applyPreset(preset: EqPreset) {
        currentPreset = preset
        val eq = equalizer ?: return
        val bass = bassBoost
        try {
            val bands = eq.numberOfBands.toInt()
            val minLevel = eq.bandLevelRange[0]
            val maxLevel = eq.bandLevelRange[1]
            val mid = ((minLevel + maxLevel) / 2).toShort()

            when (preset) {
                EqPreset.NORMAL -> {
                    for (i in 0 until bands) eq.setBandLevel(i.toShort(), mid)
                    bass?.setStrength(0)
                }
                EqPreset.DEVOTIONAL -> {
                    for (i in 0 until bands) {
                        val level = if (i in 1..2) (maxLevel * 0.45f).toInt().toShort() else mid
                        eq.setBandLevel(i.toShort(), level)
                    }
                    bass?.setStrength(150)
                }
                EqPreset.BASS_BOOST -> {
                    for (i in 0 until bands) {
                        val level = if (i == 0) (maxLevel * 0.7f).toInt().toShort() else mid
                        eq.setBandLevel(i.toShort(), level)
                    }
                    bass?.setStrength(700)
                }
                EqPreset.ACOUSTIC -> {
                    for (i in 0 until bands) {
                        val level = if (i == bands - 1 || i == 0) (maxLevel * 0.35f).toInt().toShort() else mid
                        eq.setBandLevel(i.toShort(), level)
                    }
                    bass?.setStrength(250)
                }
                EqPreset.TEMPLE -> {
                    for (i in 0 until bands) {
                        val level = if (i in 1 until bands) (maxLevel * 0.3f).toInt().toShort() else mid
                        eq.setBandLevel(i.toShort(), level)
                    }
                    bass?.setStrength(350)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun release() {
        try { equalizer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        equalizer = null
        bassBoost = null
        currentSessionId = 0
    }
}
