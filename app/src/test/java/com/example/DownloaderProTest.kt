package com.example

import android.media.MediaCodecInfo
import android.media.MediaFormat
import com.example.core.FormatUtils
import com.example.data.model.HdrFormat
import com.example.data.model.QualityTier
import com.example.network.VideoStreamExtractor
import com.example.update.AppUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloaderProTest {

    @Test
    fun qualityTierNeverArtificiallyUpscales() {
        assertEquals(QualityTier.SD_144P, QualityTier.fromDimensions(256, 144))
        assertEquals(QualityTier.SD_240P, QualityTier.fromDimensions(426, 240))
        assertEquals(QualityTier.SD_360P, QualityTier.fromDimensions(640, 360))
        assertEquals(QualityTier.SD_480P, QualityTier.fromDimensions(854, 480))
        assertEquals(QualityTier.HD_720P, QualityTier.fromDimensions(1280, 720))
        assertEquals(QualityTier.FHD_1080P, QualityTier.fromDimensions(1920, 1080))
        assertEquals(QualityTier.QHD_2K, QualityTier.fromDimensions(2560, 1440))
        assertEquals(QualityTier.UHD_4K, QualityTier.fromDimensions(3840, 2160))
        assertEquals(QualityTier.UHD_8K, QualityTier.fromDimensions(7680, 4320))
        // Vertical 9:16 4K Reel (2160x3840) must classify as 4K UHD without mislabeling
        assertEquals(QualityTier.UHD_4K, QualityTier.fromDimensions(2160, 3840))
    }

    @Test
    fun hdrDetectionStrictlyRespectsStreamMetadata() {
        val sdr = VideoStreamExtractor.detectHdrFromFormat(
            mime = MediaFormat.MIMETYPE_VIDEO_AVC,
            colorTransfer = MediaFormat.COLOR_TRANSFER_SDR_VIDEO,
            colorStandard = MediaFormat.COLOR_STANDARD_BT709,
            profile = -1
        )
        assertEquals(HdrFormat.SDR, sdr)
        assertFalse(sdr.isHdr)

        val hdr10 = VideoStreamExtractor.detectHdrFromFormat(
            mime = MediaFormat.MIMETYPE_VIDEO_HEVC,
            colorTransfer = MediaFormat.COLOR_TRANSFER_ST2084,
            colorStandard = MediaFormat.COLOR_STANDARD_BT2020,
            profile = MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10
        )
        assertEquals(HdrFormat.HDR10, hdr10)
        assertTrue(hdr10.isHdr)

        val hlg = VideoStreamExtractor.detectHdrFromFormat(
            mime = MediaFormat.MIMETYPE_VIDEO_HEVC,
            colorTransfer = MediaFormat.COLOR_TRANSFER_HLG,
            colorStandard = MediaFormat.COLOR_STANDARD_BT2020,
            profile = -1
        )
        assertEquals(HdrFormat.HLG, hlg)
        assertTrue(hlg.isHdr)

        val dv = VideoStreamExtractor.detectHdrFromFormat(
            mime = MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION,
            colorTransfer = -1,
            colorStandard = -1,
            profile = -1
        )
        assertEquals(HdrFormat.DOLBY_VISION, dv)
        assertTrue(dv.isHdr)
    }

    @Test
    fun urlNormalizationAndExtensionDetectionWorkAccurately() {
        assertEquals(
            "https://www.facebook.com/watch/?v=12345",
            VideoStreamExtractor.normalizeInputUrl("www.facebook.com/watch/?v=12345")
        )
        assertEquals(
            "https://fb.watch/abc123/",
            VideoStreamExtractor.normalizeInputUrl("fb.watch/abc123/")
        )
        assertNull(VideoStreamExtractor.normalizeInputUrl("not a url"))
        assertEquals("mp4", VideoStreamExtractor.detectExtension("video/mp4", "https://cdn.example.com/v"))
        assertEquals("webm", VideoStreamExtractor.detectExtension("video/webm", "https://cdn.example.com/v"))
        assertEquals("mkv", VideoStreamExtractor.detectExtension("", "https://cdn.example.com/sample.mkv?token=1"))
    }

    @Test
    fun formattingUtilitiesComputeAccurateSpeedBytesAndMillis() {
        assertEquals("12.5 MB/s", FormatUtils.formatSpeedMbPerSec(12_500_000L))
        assertEquals("2.45 MB/s", FormatUtils.formatSpeedMbPerSec(2_450_000L))
        assertEquals("00:04.250", FormatUtils.formatDuration(4_250L, includeMillis = true))
        assertEquals("1:02:03.005", FormatUtils.formatDuration(3_723_005L, includeMillis = true))
        assertEquals("02:05", FormatUtils.formatEta(125L))
    }

    @Test
    fun updateComparisonCorrectlyDetectsNewerVersions() {
        assertFalse(AppUpdateChecker.isUpdateAvailable(3, "1.0.2", 3, "1.0.2"))
        assertTrue(AppUpdateChecker.isUpdateAvailable(4, "1.0.3", 3, "1.0.2"))
        assertFalse(AppUpdateChecker.isUpdateAvailable(4, "1.0.3", 4, "1.0.3"))
        assertTrue(AppUpdateChecker.isUpdateAvailable(5, "1.0.4", 4, "1.0.3"))
        assertTrue(AppUpdateChecker.isUpdateAvailable(6, "1.0.5", 5, "1.0.4"))
        assertFalse(AppUpdateChecker.isUpdateAvailable(6, "1.0.5", 6, "1.0.5"))
        assertTrue(AppUpdateChecker.isUpdateAvailable(0, "1.0.3", 3, "1.0.2"))
        assertFalse(AppUpdateChecker.isUpdateAvailable(2, "1.0.1", 3, "1.0.2"))
        assertTrue(AppUpdateChecker.compareSemver("v1.0.10", "v1.0.2") > 0)
    }

    @Test
    fun facebookVideoIdExtractionIsolatesRequestedTargetId() {
        assertEquals(
            "123456789012345",
            VideoStreamExtractor.extractFacebookVideoId("https://www.facebook.com/reel/123456789012345/?s=single")
        )
        assertEquals(
            "987654321098765",
            VideoStreamExtractor.extractFacebookVideoId("https://www.facebook.com/watch/?v=987654321098765&ref=sharing")
        )
        assertEquals(
            "555666777888",
            VideoStreamExtractor.extractFacebookVideoId("https://www.facebook.com/creator/videos/555666777888/")
        )
        assertNull(VideoStreamExtractor.extractFacebookVideoId("https://fb.watch/abc123/"))
    }

    @Test
    fun sharedUrlExtractionHandlesFacebookShareTextAndTrailingPunctuation() {
        assertEquals(
            "https://www.facebook.com/share/r/1AbCdEfGhI/",
            VideoStreamExtractor.extractSharedUrl("Check out this reel! https://www.facebook.com/share/r/1AbCdEfGhI/,")
        )
        assertEquals(
            "https://www.facebook.com/share/v/xyz98765/",
            VideoStreamExtractor.extractSharedUrl("(https://www.facebook.com/share/v/xyz98765/)")
        )
        assertEquals(
            "https://fb.watch/uVwXyZ123/",
            VideoStreamExtractor.extractSharedUrl("Watch on Facebook https://fb.watch/uVwXyZ123/!")
        )
    }

    @Test
    fun htmlEntityDecodingResolvesHexAndDecimalCharacters() {
        val raw = "46K views &#xb7; 8.9K reactions | &#x909;&#x939;&#x93e;&#x915;&#x94b;"
        assertEquals("46K views · 8.9K reactions | उहाको", VideoStreamExtractor.decodeHtmlEntities(raw))
        assertEquals("Hello & 'World'", VideoStreamExtractor.decodeHtmlEntities("Hello &amp; &#039;World&#x27;"))
    }
}
