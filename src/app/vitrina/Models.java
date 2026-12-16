package app.vitrina;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public class Models {
    static String str(JSONObject o, String k) {
        if (o == null || o.isNull(k)) return "";
        return o.optString(k, "");
    }

    static class Page<T> {
        List<T> items = new ArrayList<>();
        int page, totalPages, total;
        boolean hasMore() { return page + 1 < totalPages; }
    }

    static class Brief {
        long appId, versionCode;
        String pkg = "", name = "", desc = "", icon = "", downloads = "";
        double rating;
        int votes, minSdk;
        /** Подходит ли для ТВ по данным RuStore: 1 — да, 0 — нет (только смартфон), -1 — в списке не сказано. */
        int tv = -1;

        static Brief from(JSONObject o) {
            Brief b = new Brief();
            TvSignals ts = TvSignals.from(o);
            b.tv = ts.isTv() ? 1 : ts.phoneOnly() ? 0 : -1;
            if (ts.sawKeys) TvCatalog.sawSignals();
            b.appId = o.optLong("appId");
            b.pkg = str(o, "packageName");
            b.name = str(o, "appName");
            b.desc = str(o, "shortDescription");
            b.icon = str(o, "iconUrl");
            b.downloads = str(o, "roundedDownloadsText");
            b.rating = o.optDouble("averageUserRating", 0);
            if (Double.isNaN(b.rating)) b.rating = 0;
            b.votes = o.optInt("totalRatings");
            b.minSdk = o.optInt("minSdkVersion");
            b.versionCode = o.optLong("versionCode");
            return b;
        }

        static Brief from(Info i) {
            Brief b = new Brief();
            b.appId = i.appId; b.pkg = i.pkg; b.name = i.name; b.desc = i.shortDesc; b.icon = i.icon;
            b.downloads = i.downloadsText; b.rating = i.rating; b.votes = i.votes; b.minSdk = i.minSdk;
            b.versionCode = i.versionCode;
            if (i.tvs != null) b.tv = i.tvs.isTv() ? 1 : i.tvs.phoneOnly() ? 0 : -1;
            return b;
        }
    }

    static class Info {
        long appId, versionCode, fileSize, downloadsNum;
        String pkg = "", name = "", company = "", shortDesc = "", fullDesc = "", whatsNew = "", icon = "",
                versionName = "", minAndroid = "", downloadsText = "", updated = "", published = "", age = "";
        int minSdk, targetSdk, votes;
        double rating;
        List<String> cats = new ArrayList<>();
        List<String> shots = new ArrayList<>();
        /** Скриншоты, сделанные для ТВ, и те, что горизонтальные (по данным RuStore). */
        List<String> shotsTv = new ArrayList<>();
        java.util.Set<String> landscape = new java.util.HashSet<>();
        /** Тексты и значок для ТВ, если RuStore их отдаёт. */
        String iconTv = "", shortDescTv = "", fullDescTv = "", whatsNewTv = "";
        TvSignals tvs = new TvSignals();
        /** Ответ RuStore как есть (для окна «Совместимость с ТВ»). */
        String raw = "";

        boolean tv() { return Prefs.catalogTv(); }
        String iconFor() { return tv() && !iconTv.isEmpty() ? iconTv : icon; }
        String shortFor() { return tv() && !shortDescTv.isEmpty() ? shortDescTv : shortDesc; }
        String fullFor() { return tv() && !fullDescTv.isEmpty() ? fullDescTv : fullDesc; }
        String whatsNewFor() { return tv() && !whatsNewTv.isEmpty() ? whatsNewTv : whatsNew; }
        List<String> shotsFor() { return tv() && !shotsTv.isEmpty() ? shotsTv : shots; }

        static Info from(JSONObject o) {
            Info i = new Info();
            i.tvs = TvSignals.from(o);
            if (i.tvs.sawKeys) TvCatalog.sawSignals();
            i.iconTv = str(o, "iconUrlTv");
            i.shortDescTv = str(o, "shortDescriptionTv");
            i.fullDescTv = str(o, "fullDescriptionTv");
            i.whatsNewTv = str(o, "whatsNewTv");
            String rawJson = o.toString();
            i.raw = rawJson.length() > 60000 ? rawJson.substring(0, 60000) : rawJson;
            i.appId = o.optLong("appId");
            i.pkg = str(o, "packageName");
            i.name = str(o, "appName");
            i.company = str(o, "companyName");
            i.shortDesc = str(o, "shortDescription");
            i.fullDesc = str(o, "fullDescription");
            i.whatsNew = str(o, "whatsNew");
            i.icon = str(o, "iconUrl");
            i.versionName = str(o, "versionName");
            i.versionCode = o.optLong("versionCode");
            i.fileSize = o.optLong("fileSize");
            i.minSdk = o.optInt("minSdkVersion");
            i.targetSdk = o.optInt("targetSdkVersion");
            i.minAndroid = str(o, "minAndroidVersion");
            i.downloadsNum = o.optLong("downloads");
            i.downloadsText = str(o, "roundedDownloadsText");
            i.updated = str(o, "appVerUpdatedAt");
            i.published = str(o, "firstPublishedAt");
            i.age = str(o, "ageLegal");
            JSONObject r = o.optJSONObject("rating");
            if (r != null) { i.rating = r.optDouble("average", 0); i.votes = r.optInt("votes"); }
            if (Double.isNaN(i.rating)) i.rating = 0;
            JSONArray cs = o.optJSONArray("categories");
            if (cs != null) for (int k = 0; k < cs.length(); k++) { String s = cs.optString(k, ""); if (!s.isEmpty()) i.cats.add(s); }
            JSONArray fs = o.optJSONArray("fileUrls");
            if (fs != null) {
                final List<long[]> order = new ArrayList<>();
                List<String> urls = new ArrayList<>(), devs = new ArrayList<>(), ors = new ArrayList<>();
                for (int k = 0; k < fs.length(); k++) {
                    JSONObject f = fs.optJSONObject(k);
                    if (f != null && "SCREENSHOT".equals(str(f, "type")) && !str(f, "fileUrl").isEmpty()) {
                        order.add(new long[]{f.optInt("ordinal"), urls.size()});
                        urls.add(str(f, "fileUrl"));
                        devs.add(str(f, "deviceType"));
                        ors.add(str(f, "orientation"));
                    }
                }
                Collections.sort(order, new Comparator<long[]>() {
                    @Override public int compare(long[] a, long[] b) { return Long.compare(a[0], b[0]); }
                });
                for (long[] x : order) {
                    int idx = (int) x[1];
                    String u = urls.get(idx);
                    i.shots.add(u);
                    if ("TV".equalsIgnoreCase(devs.get(idx))) i.shotsTv.add(u);
                    if ("LANDSCAPE".equalsIgnoreCase(ors.get(idx))) i.landscape.add(u);
                }
            }
            return i;
        }
    }

    static class Version {
        String name = "", whatsNew = "", date = "";
        long code;
        static Version from(JSONObject o) {
            Version v = new Version();
            v.name = str(o, "versionName"); v.code = o.optLong("versionCode");
            v.whatsNew = str(o, "whatsNew"); v.date = str(o, "appVerUpdatedAt");
            return v;
        }
    }

    static class Comment {
        long id;
        int stars, likes, dislikes;
        String author = "", date = "", text = "", devReply = "", devDate = "";
        static Comment from(JSONObject o) {
            Comment c = new Comment();
            c.id = o.optLong("commentId");
            c.stars = o.optInt("appRating");
            c.author = str(o, "firstName");
            c.date = str(o, "commentDate");
            c.text = str(o, "commentText");
            c.likes = o.optInt("likeCounter");
            c.dislikes = o.optInt("dislikeCounter");
            c.devReply = str(o, "devResponse");
            c.devDate = str(o, "devResponseDate");
            return c;
        }
    }

    static class Link {
        String url = "", hash = "";
        long size;
    }

    static class Short {
        long appId, versionCode;
        String pkg = "", name = "", icon = "";
        static Short from(JSONObject o) {
            Short s = new Short();
            s.appId = o.optLong("appId"); s.versionCode = o.optLong("versionCode");
            s.pkg = str(o, "packageName"); s.name = str(o, "appName"); s.icon = str(o, "iconUrl");
            return s;
        }
    }

    static class RatingStats {
        int[] counts = new int[5];   // индекс 0 — одна звезда, 4 — пять
        int total;
        double avg;
    }
}
