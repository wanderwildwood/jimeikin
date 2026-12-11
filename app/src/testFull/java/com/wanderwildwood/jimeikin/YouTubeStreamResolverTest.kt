package com.wanderwildwood.jimeikin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod

/**
 * Unit tests for [YouTubeStreamResolver.keepOriginalStreams].
 *
 * These tests construct [AudioStream] objects with the NewPipeExtractor
 * [AudioStream.Builder] and verify the original-stream narrowing logic
 * without hitting the network.
 *
 * NewPipeExtractor v0.27.1 AudioStream.Builder API (Java setters):
 *   setId(String), setContent(String, boolean), setMediaFormat(MediaFormat),
 *   setDeliveryMethod(DeliveryMethod), setAverageBitrate(int),
 *   setAudioTrackType(AudioTrackType), build()
 */
class YouTubeStreamResolverTest {

    private fun audioStream(
        bitrateKbps: Int,
        trackType: AudioTrackType?,
        format: MediaFormat = MediaFormat.M4A,
    ): AudioStream =
        AudioStream.Builder()
            .setId("itag-${bitrateKbps}")
            .setContent("https://example.com/stream-${bitrateKbps}.m4a", true)
            .setMediaFormat(format)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAverageBitrate(bitrateKbps * 1000)
            .apply { if (trackType != null) setAudioTrackType(trackType) }
            .build()

    /**
     * Test 1: dubbed 160 kbps + original 128 kbps -> original
     * The resolver should keep only the ORIGINAL stream (128 kbps) and discard
     * the DUBBED one (160 kbps), so the bitrate cap of 160 still selects the original.
     */
    @Test
    fun `dubbed 160 kbps and original 128 kbps yields original`() {
        val streams = listOf(
            audioStream(160, AudioTrackType.DUBBED),
            audioStream(128, AudioTrackType.ORIGINAL),
        )
        val narrowed = YouTubeStreamResolver().keepOriginalStreams(streams)
        assertEquals(1, narrowed.size)
        assertEquals(AudioTrackType.ORIGINAL, narrowed[0].audioTrackType)
        assertEquals(128000, narrowed[0].averageBitrate)
    }

    /**
     * Test 2: only dubbed -> dubbed (fallback)
     * When every stream is explicitly non-original, the function returns all of them
     * unchanged so the caller can still pick the best bitrate.
     */
    @Test
    fun onlyDubbedStreamsReturnsAll() {
        val streams = listOf(
            audioStream(160, AudioTrackType.DUBBED),
            audioStream(128, AudioTrackType.DUBBED),
        )
        val narrowed = YouTubeStreamResolver().keepOriginalStreams(streams)
        assertEquals(2, narrowed.size)
        // Both streams survive unchanged.
        assertTrue(narrowed.all { it.audioTrackType == AudioTrackType.DUBBED })
    }

    /**
     * Test 3: all null types -> unchanged behaviour
     * When every stream has a null track type (single-track videos), we treat them
     * as original, so all survive - the same behaviour as before this change.
     */
    @Test
    fun allNullTypesReturnsAll() {
        val streams = listOf(
            audioStream(160, null),
            audioStream(128, null),
            audioStream(96, null),
        )
        val narrowed = YouTubeStreamResolver().keepOriginalStreams(streams)
        assertEquals(3, narrowed.size)
        // All null-typed streams survive.
        assertTrue(narrowed.all { it.audioTrackType == null })
    }

    /**
     * Additional: mixed ORIGINAL + null + DUBBED -> only ORIGINAL and null (both treated as original).
     */
    @Test
    fun `original and null and dubbed keeps original and null`() {
        val streams = listOf(
            audioStream(160, AudioTrackType.DUBBED),
            audioStream(128, AudioTrackType.ORIGINAL),
            audioStream(96, null),
        )
        val narrowed = YouTubeStreamResolver().keepOriginalStreams(streams)
        assertEquals(2, narrowed.size)
        assertTrue(narrowed.none { it.audioTrackType == AudioTrackType.DUBBED })
    }

    /**
     * Additional: DESCRIPTIVE is not original, so it is filtered out.
     */
    @Test
    fun descriptiveIsFilteredOut() {
        val streams = listOf(
            audioStream(160, AudioTrackType.DESCRIPTIVE),
            audioStream(128, AudioTrackType.ORIGINAL),
        )
        val narrowed = YouTubeStreamResolver().keepOriginalStreams(streams)
        assertEquals(1, narrowed.size)
        assertEquals(AudioTrackType.ORIGINAL, narrowed[0].audioTrackType)
    }

    /**
     * Additional: SECONDARY is not original, so it is filtered out.
     */
    @Test
    fun secondaryIsFilteredOut() {
        val streams = listOf(
            audioStream(160, AudioTrackType.SECONDARY),
            audioStream(128, AudioTrackType.ORIGINAL),
        )
        val narrowed = YouTubeStreamResolver().keepOriginalStreams(streams)
        assertEquals(1, narrowed.size)
        assertEquals(AudioTrackType.ORIGINAL, narrowed[0].audioTrackType)
    }
}
