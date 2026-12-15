package com.uniqueselect.browser;

import android.net.Uri;
import android.os.Build;
import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AdBlocker {
    private static final Set<String> BLOCKED_DOMAINS = new HashSet<>(Arrays.asList(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "google-analytics.com",
            "googletagmanager.com",
            "googletagservices.com",
            "adservice.google.com",
            "pagead2.googlesyndication.com",
            "ads.youtube.com",
            "connect.facebook.net",
            "pixel.facebook.com",
            "an.facebook.com",
            "ads.twitter.com",
            "analytics.twitter.com",
            "ads-api.twitter.com",
            "ads.tiktok.com",
            "analytics.tiktok.com",
            "adnxs.com",
            "amazon-adsystem.com",
            "criteo.com",
            "criteo.net",
            "taboola.com",
            "outbrain.com",
            "pubmatic.com",
            "rubiconproject.com",
            "openx.net",
            "casalemedia.com",
            "indexww.com",
            "scorecardresearch.com",
            "quantserve.com",
            "chartbeat.com",
            "chartbeat.net",
            "moatads.com",
            "serving-sys.com",
            "zedo.com",
            "adsrvr.org",
            "adroll.com",
            "adform.net",
            "adcolony.com",
            "applovin.com",
            "unityads.unity3d.com",
            "vungle.com",
            "inmobi.com",
            "mopub.com",
            "chartboost.com",
            "mixpanel.com",
            "segment.io",
            "segment.com",
            "hotjar.com",
            "fullstory.com",
            "clarity.ms",
            "appsflyer.com",
            "adjust.com",
            "branch.io",
            "amplitude.com",
            "heapanalytics.com",
            "newrelic.com",
            "nr-data.net",
            "bugsnag.com",
            "sentry.io",
            "omtrdc.net",
            "2o7.net",
            "demdex.net",
            "krxd.net",
            "bluekai.com",
            "exelator.com",
            "mathtag.com",
            "rlcdn.com",
            "tapad.com",
            "sharethrough.com",
            "triplelift.com",
            "bidswitch.net",
            "33across.com",
            "smartadserver.com",
            "spotxchange.com",
            "teads.tv",
            "yieldmo.com",
            "mgid.com",
            "revcontent.com",
            "propellerads.com",
            "popads.net",
            "popcash.net",
            "exoclick.com",
            "juicyads.com",
            "trafficjunky.net",
            "ads.yahoo.com",
            "gemini.yahoo.com",
            "analytics.yahoo.com",
            "bat.bing.com",
            "c.bing.com",
            "mc.yandex.ru",
            "an.yandex.ru"
    ));

    private AdBlocker() {}

    public static boolean isBlockedUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return false;
        Uri uri;
        try {
            uri = Uri.parse(rawUrl);
        } catch (Exception e) {
            return false;
        }
        String host = uri.getHost();
        if (host == null || host.isEmpty()) return false;
        host = host.toLowerCase(Locale.US);

        String candidate = host;
        while (true) {
            if (BLOCKED_DOMAINS.contains(candidate)) {
                return true;
            }
            int dot = candidate.indexOf('.');
            if (dot < 0 || dot + 1 >= candidate.length()) break;
            candidate = candidate.substring(dot + 1);
        }
        return false;
    }

    public static WebResourceResponse emptyResponse() {
        ByteArrayInputStream empty = new ByteArrayInputStream(new byte[0]);
        if (Build.VERSION.SDK_INT >= 21) {
            Map<String, String> headers = new HashMap<>();
            headers.put("Access-Control-Allow-Origin", "*");
            return new WebResourceResponse("text/plain", "utf-8", 204, "No Content", headers, empty);
        }
        return new WebResourceResponse("text/plain", "utf-8", empty);
    }
}
