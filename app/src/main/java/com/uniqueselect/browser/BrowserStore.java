package com.uniqueselect.browser;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.regex.Pattern;

public final class BrowserStore {
    public static final String DEFAULT_THEME = "#818CF8";
    public static final String DEFAULT_ENGINE = "google";
    private static final String PREFS_NAME = "unique_select_browser_prefs";

    private static final String KEY_THEME = "theme_color";
    private static final String KEY_ENGINE = "search_engine";
    private static final String KEY_CUSTOM_ENGINES = "custom_engines_json";
    private static final String KEY_SHIELD = "ad_shield";
    private static final String KEY_HTTPS_ONLY = "https_only";
    private static final String KEY_DESKTOP = "desktop_mode";
    private static final String KEY_NIGHT_PAGE = "night_page";
    private static final String KEY_BLUE_LIGHT = "blue_light_filter";
    private static final String KEY_BLUE_INTENSITY = "blue_light_intensity";
    private static final String KEY_CUSTOM_DNS = "custom_dns_endpoint";
    private static final String KEY_JS_ENABLED = "js_enabled";
    private static final String KEY_TOTAL_BLOCKED = "total_blocked";
    private static final String KEY_BOOKMARKS = "bookmarks_json";
    private static final String KEY_HISTORY = "history_json";
    private static final String KEY_DOWNLOADS = "downloads_json";

    private static final Pattern HEX_PATTERN = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Pattern IPV4_PATTERN = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$");

    private BrowserStore() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String normalizeHex(String raw) {
        if (raw == null) return null;
        String s = raw.replaceAll("\\s+", "");
        if (!s.isEmpty() && s.charAt(0) != '#') s = "#" + s;
        if (!HEX_PATTERN.matcher(s).matches()) return null;
        return s.toUpperCase(Locale.US);
    }

    public static String getThemeColor(Context ctx) {
        String hex = prefs(ctx).getString(KEY_THEME, DEFAULT_THEME);
        String normalized = normalizeHex(hex);
        return normalized != null ? normalized : DEFAULT_THEME;
    }

    public static void saveThemeColor(Context ctx, String hex) {
        String normalized = normalizeHex(hex);
        if (normalized != null) {
            prefs(ctx).edit().putString(KEY_THEME, normalized).apply();
        }
    }

    public static JSONObject getPreferencesJson(Context ctx) {
        SharedPreferences p = prefs(ctx);
        JSONObject obj = new JSONObject();
        try {
            obj.put("searchEngine", p.getString(KEY_ENGINE, DEFAULT_ENGINE));
            obj.put("adShield", p.getBoolean(KEY_SHIELD, true));
            obj.put("httpsOnly", p.getBoolean(KEY_HTTPS_ONLY, true));
            obj.put("desktopMode", p.getBoolean(KEY_DESKTOP, false));
            obj.put("nightPage", p.getBoolean(KEY_NIGHT_PAGE, false));
            obj.put("blueLight", p.getBoolean(KEY_BLUE_LIGHT, false));
            obj.put("blueIntensity", p.getInt(KEY_BLUE_INTENSITY, 50));
            obj.put("customDns", p.getString(KEY_CUSTOM_DNS, CustomDnsResolver.MODE_SYSTEM));
            obj.put("customDnsLabel", CustomDnsResolver.labelForEndpoint(
                    p.getString(KEY_CUSTOM_DNS, CustomDnsResolver.MODE_SYSTEM)));
            obj.put("jsEnabled", p.getBoolean(KEY_JS_ENABLED, true));
            obj.put("totalBlocked", p.getLong(KEY_TOTAL_BLOCKED, 0L));
        } catch (Exception ignored) {}
        return obj;
    }

    public static void savePreference(Context ctx, String key, Object val) {
        SharedPreferences.Editor ed = prefs(ctx).edit();
        if ("searchEngine".equals(key) && val instanceof String) {
            ed.putString(KEY_ENGINE, (String) val);
        } else if ("adShield".equals(key) && val instanceof Boolean) {
            ed.putBoolean(KEY_SHIELD, (Boolean) val);
        } else if ("httpsOnly".equals(key) && val instanceof Boolean) {
            ed.putBoolean(KEY_HTTPS_ONLY, (Boolean) val);
        } else if ("desktopMode".equals(key) && val instanceof Boolean) {
            ed.putBoolean(KEY_DESKTOP, (Boolean) val);
        } else if ("nightPage".equals(key) && val instanceof Boolean) {
            ed.putBoolean(KEY_NIGHT_PAGE, (Boolean) val);
        } else if ("blueLight".equals(key) && val instanceof Boolean) {
            ed.putBoolean(KEY_BLUE_LIGHT, (Boolean) val);
        } else if ("blueIntensity".equals(key) && val instanceof Integer) {
            int v = Math.max(10, Math.min(85, (Integer) val));
            ed.putInt(KEY_BLUE_INTENSITY, v);
        } else if ("customDns".equals(key) && val instanceof String) {
            ed.putString(KEY_CUSTOM_DNS, ((String) val).trim());
            CustomDnsResolver.clearCache();
        } else if ("jsEnabled".equals(key) && val instanceof Boolean) {
            ed.putBoolean(KEY_JS_ENABLED, (Boolean) val);
        }
        ed.apply();
    }

    public static String getSearchEngine(Context ctx) {
        return prefs(ctx).getString(KEY_ENGINE, DEFAULT_ENGINE);
    }

    public static JSONArray getCustomEngines(Context ctx) {
        try {
            return new JSONArray(prefs(ctx).getString(KEY_CUSTOM_ENGINES, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static void addCustomEngine(Context ctx, String name, String urlTemplate, boolean setAsDefault) {
        if (name == null || name.trim().isEmpty() || urlTemplate == null || urlTemplate.trim().isEmpty()) {
            return;
        }
        String id = "custom:" + System.currentTimeMillis();
        String cleanTemplate = urlTemplate.trim();
        if (!cleanTemplate.startsWith("http://") && !cleanTemplate.startsWith("https://")) {
            cleanTemplate = "https://" + cleanTemplate;
        }
        JSONArray arr = getCustomEngines(ctx);
        try {
            JSONObject obj = new JSONObject();
            obj.put("id", id);
            obj.put("name", name.trim());
            obj.put("template", cleanTemplate);
            arr.put(obj);
            SharedPreferences.Editor ed = prefs(ctx).edit().putString(KEY_CUSTOM_ENGINES, arr.toString());
            if (setAsDefault) {
                ed.putString(KEY_ENGINE, id);
            }
            ed.apply();
        } catch (Exception ignored) {}
    }

    public static void removeCustomEngine(Context ctx, String id) {
        if (id == null) return;
        JSONArray arr = getCustomEngines(ctx);
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && !id.equals(o.optString("id", ""))) {
                next.put(o);
            }
        }
        SharedPreferences.Editor ed = prefs(ctx).edit().putString(KEY_CUSTOM_ENGINES, next.toString());
        if (id.equals(getSearchEngine(ctx))) {
            ed.putString(KEY_ENGINE, DEFAULT_ENGINE);
        }
        ed.apply();
    }

    public static boolean isAdShieldEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SHIELD, true);
    }

    public static boolean isHttpsOnly(Context ctx) {
        return prefs(ctx).getBoolean(KEY_HTTPS_ONLY, true);
    }

    public static boolean isDesktopMode(Context ctx) {
        return prefs(ctx).getBoolean(KEY_DESKTOP, false);
    }

    public static boolean isNightPage(Context ctx) {
        return prefs(ctx).getBoolean(KEY_NIGHT_PAGE, false);
    }

    public static boolean isBlueLightEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_BLUE_LIGHT, false);
    }

    public static int getBlueLightIntensity(Context ctx) {
        return prefs(ctx).getInt(KEY_BLUE_INTENSITY, 50);
    }

    public static String getCustomDns(Context ctx) {
        return prefs(ctx).getString(KEY_CUSTOM_DNS, CustomDnsResolver.MODE_SYSTEM);
    }

    public static boolean isJsEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_JS_ENABLED, true);
    }

    public static long incrementBlocked(Context ctx) {
        long next = prefs(ctx).getLong(KEY_TOTAL_BLOCKED, 0L) + 1L;
        prefs(ctx).edit().putLong(KEY_TOTAL_BLOCKED, next).apply();
        return next;
    }

    public static long getTotalBlocked(Context ctx) {
        return prefs(ctx).getLong(KEY_TOTAL_BLOCKED, 0L);
    }

    /**
     * Returns user-saved bookmarks only (no pre-seeded third-party sites).
     */
    public static JSONArray getBookmarks(Context ctx) {
        try {
            return new JSONArray(prefs(ctx).getString(KEY_BOOKMARKS, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static void saveBookmarks(Context ctx, JSONArray arr) {
        prefs(ctx).edit().putString(KEY_BOOKMARKS, arr.toString()).apply();
    }

    public static boolean isBookmarked(Context ctx, String url) {
        if (url == null || url.isEmpty()) return false;
        String clean = normalizeUrlForCompare(url);
        JSONArray arr = getBookmarks(ctx);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && clean.equals(normalizeUrlForCompare(o.optString("url", "")))) {
                return true;
            }
        }
        return false;
    }

    public static boolean toggleBookmark(Context ctx, String title, String url, boolean pinned) {
        if (url == null || url.trim().isEmpty()) return false;
        String clean = normalizeUrlForCompare(url);
        JSONArray arr = getBookmarks(ctx);
        JSONArray next = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (clean.equals(normalizeUrlForCompare(o.optString("url", "")))) {
                removed = true;
            } else {
                next.put(o);
            }
        }
        if (!removed) {
            try {
                JSONObject item = new JSONObject();
                String safeTitle = (title == null || title.trim().isEmpty()) ? extractHost(url) : title.trim();
                item.put("title", safeTitle);
                item.put("url", url.trim());
                item.put("tag", extractHost(url));
                item.put("pinned", pinned);
                item.put("addedAt", System.currentTimeMillis());
                JSONArray prepended = new JSONArray();
                prepended.put(item);
                for (int i = 0; i < next.length(); i++) {
                    prepended.put(next.get(i));
                }
                next = prepended;
            } catch (Exception ignored) {}
        }
        saveBookmarks(ctx, next);
        return !removed;
    }

    public static void addOrPinBookmark(Context ctx, String title, String url, boolean pinned) {
        if (url == null || url.trim().isEmpty()) return;
        String clean = normalizeUrlForCompare(url);
        JSONArray arr = getBookmarks(ctx);
        JSONArray next = new JSONArray();
        try {
            JSONObject item = new JSONObject();
            String safeTitle = (title == null || title.trim().isEmpty()) ? extractHost(url) : title.trim();
            item.put("title", safeTitle);
            item.put("url", url.trim());
            item.put("tag", extractHost(url));
            item.put("pinned", pinned);
            item.put("addedAt", System.currentTimeMillis());
            next.put(item);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !clean.equals(normalizeUrlForCompare(o.optString("url", "")))) {
                    next.put(o);
                }
            }
            saveBookmarks(ctx, next);
        } catch (Exception ignored) {}
    }

    public static void removeBookmark(Context ctx, String url) {
        if (url == null) return;
        String clean = normalizeUrlForCompare(url);
        JSONArray arr = getBookmarks(ctx);
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && !clean.equals(normalizeUrlForCompare(o.optString("url", "")))) {
                next.put(o);
            }
        }
        saveBookmarks(ctx, next);
    }

    public static JSONArray getHistory(Context ctx) {
        try {
            return new JSONArray(prefs(ctx).getString(KEY_HISTORY, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static void recordHistory(Context ctx, String title, String url) {
        if (url == null || url.isEmpty() || url.startsWith("about:") || url.startsWith("file:///android_asset")) {
            return;
        }
        JSONArray old = getHistory(ctx);
        JSONArray next = new JSONArray();
        try {
            JSONObject entry = new JSONObject();
            String safeTitle = (title == null || title.trim().isEmpty()) ? extractHost(url) : title.trim();
            entry.put("title", safeTitle);
            entry.put("url", url);
            entry.put("visitedAt", System.currentTimeMillis());
            next.put(entry);

            for (int i = 0; i < old.length() && next.length() < 250; i++) {
                JSONObject prev = old.optJSONObject(i);
                if (prev == null) continue;
                if (i == 0 && url.equals(prev.optString("url", ""))) {
                    continue;
                }
                next.put(prev);
            }
            prefs(ctx).edit().putString(KEY_HISTORY, next.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static void removeHistoryEntry(Context ctx, int index) {
        JSONArray old = getHistory(ctx);
        if (index < 0 || index >= old.length()) return;
        JSONArray next = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            if (i != index) {
                Object item = old.opt(i);
                if (item != null) next.put(item);
            }
        }
        prefs(ctx).edit().putString(KEY_HISTORY, next.toString()).apply();
    }

    public static void clearHistory(Context ctx) {
        prefs(ctx).edit().putString(KEY_HISTORY, "[]").apply();
    }

    public static JSONArray getDownloads(Context ctx) {
        try {
            return new JSONArray(prefs(ctx).getString(KEY_DOWNLOADS, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static void recordDownload(Context ctx, String fileName, String url, String mimeType) {
        JSONArray old = getDownloads(ctx);
        JSONArray next = new JSONArray();
        try {
            JSONObject entry = new JSONObject();
            entry.put("name", fileName);
            entry.put("url", url);
            entry.put("mime", mimeType == null ? "" : mimeType);
            entry.put("time", System.currentTimeMillis());
            next.put(entry);
            for (int i = 0; i < old.length() && next.length() < 30; i++) {
                JSONObject prev = old.optJSONObject(i);
                if (prev != null) next.put(prev);
            }
            prefs(ctx).edit().putString(KEY_DOWNLOADS, next.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static void clearDownloads(Context ctx) {
        prefs(ctx).edit().putString(KEY_DOWNLOADS, "[]").apply();
    }

    public static String resolveInputToUrl(Context ctx, String rawInput, String engine, boolean httpsOnly) {
        if (rawInput == null) return searchUrl(ctx, "", engine);
        String trimmed = rawInput.trim();
        if (trimmed.isEmpty()) return searchUrl(ctx, "", engine);

        String lower = trimmed.toLowerCase(Locale.US);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            if (httpsOnly && lower.startsWith("http://") && !isLocalUrl(trimmed)) {
                return "https://" + trimmed.substring(7);
            }
            return trimmed;
        }
        if (lower.startsWith("file://") || lower.startsWith("about:") || lower.startsWith("data:")) {
            return trimmed;
        }

        boolean looksLikeUrl = !trimmed.contains(" ")
                && (trimmed.contains(".") || lower.startsWith("localhost") || IPV4_PATTERN.matcher(trimmed).matches());
        if (looksLikeUrl) {
            boolean local = isLocalHost(trimmed);
            String scheme = (httpsOnly && !local) ? "https://" : (local ? "http://" : "https://");
            return scheme + trimmed;
        }
        return searchUrl(ctx, trimmed, engine);
    }

    public static String searchUrl(Context ctx, String query, String engine) {
        String q;
        try {
            q = java.net.URLEncoder.encode(query == null ? "" : query, "UTF-8");
        } catch (Exception e) {
            q = "";
        }
        if (engine != null && engine.startsWith("custom:") && ctx != null) {
            JSONArray customs = getCustomEngines(ctx);
            for (int i = 0; i < customs.length(); i++) {
                JSONObject o = customs.optJSONObject(i);
                if (o != null && engine.equals(o.optString("id", ""))) {
                    String tpl = o.optString("template", "");
                    if (!tpl.isEmpty()) {
                        if (tpl.contains("%s")) return tpl.replace("%s", q);
                        return tpl + q;
                    }
                }
            }
        }
        if ("duckduckgo".equals(engine)) return "https://duckduckgo.com/?q=" + q;
        if ("startpage".equals(engine)) return "https://www.startpage.com/sp/search?query=" + q;
        if ("brave".equals(engine)) return "https://search.brave.com/search?q=" + q;
        if ("qwant".equals(engine)) return "https://www.qwant.com/?q=" + q;
        if ("bing".equals(engine)) return "https://www.bing.com/search?q=" + q;
        return "https://www.google.com/search?q=" + q;
    }

    public static boolean isLocalUrl(String url) {
        return isLocalHost(extractHost(url));
    }

    private static boolean isLocalHost(String hostAndPort) {
        if (hostAndPort == null) return false;
        String host = hostAndPort.toLowerCase(Locale.US);
        int slash = host.indexOf('/');
        if (slash >= 0) host = host.substring(0, slash);
        int colon = host.indexOf(':');
        if (colon >= 0) host = host.substring(0, colon);
        if ("localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host) || host.endsWith(".local")) {
            return true;
        }
        return host.startsWith("192.168.") || host.startsWith("10.")
                || host.matches("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*");
    }

    public static String extractHost(String url) {
        if (url == null) return "";
        try {
            android.net.Uri u = android.net.Uri.parse(url);
            String host = u.getHost();
            if (host != null && !host.isEmpty()) {
                return host.startsWith("www.") ? host.substring(4) : host;
            }
        } catch (Exception ignored) {}
        return url;
    }

    private static String normalizeUrlForCompare(String url) {
        String s = url == null ? "" : url.trim();
        while (s.endsWith("/") && s.length() > 8) {
            s = s.substring(0, s.length() - 1);
        }
        return s.toLowerCase(Locale.US);
    }
}
