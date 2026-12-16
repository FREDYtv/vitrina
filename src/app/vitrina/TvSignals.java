package app.vitrina;

import java.util.Iterator;
import java.util.Locale;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Что RuStore сообщает о поддержке телевизора. Поля описаны в документации RuStore API: у версии приложения есть
 * {@code deviceTypes} («PHONE», «TV»), у скриншотов {@code deviceType}, а для ТВ отдельные {@code iconUrlTv},
 * {@code shortDescriptionTv}, {@code fullDescriptionTv}, {@code whatsNewTv}. Любого из таких признаков достаточно,
 * чтобы считать приложение подходящим для ТВ; прямая пометка «только PHONE» означает обратное.
 */
final class TvSignals {
    boolean deviceTv, devicePhone, tvIcon, tvText, tvTag;
    int tvShots, phoneShots;
    /** Хоть одно из ТВ-полей присутствует в ответе (даже пустое): значит, API вообще сообщает такие сведения. */
    boolean sawKeys;

    private static final Pattern TAG = Pattern.compile("(?iu)(android\\s*-?\\s*tv|google\\s*tv|smart\\s*tv|для\\s+тв|для\\s+телевизор|^\\s*tv\\s*$|^\\s*тв\\s*$|телевидение)");
    private static final Pattern CAT = Pattern.compile("(?i)^(tv|android[-_ ]?tv|television)$");

    boolean isTv() { return deviceTv || tvShots > 0 || tvIcon || tvText || tvTag; }

    /** RuStore прямо указывает, что приложение только для телефона. */
    boolean phoneOnly() { return devicePhone && !isTv(); }

    static TvSignals from(JSONObject o) {
        TvSignals s = new TvSignals();
        if (o == null) return s;
        s.scan(o, 0);
        JSONArray fs = o.optJSONArray("fileUrls");
        if (fs != null) for (int i = 0; i < fs.length(); i++) {
            JSONObject f = fs.optJSONObject(i);
            if (f == null || !"SCREENSHOT".equals(f.optString("type"))) continue;
            if (f.has("deviceType") && !f.isNull("deviceType")) {
                s.sawKeys = true;
                String dt = f.optString("deviceType");
                if ("TV".equalsIgnoreCase(dt)) s.tvShots++; else if ("PHONE".equalsIgnoreCase(dt)) s.phoneShots++;
            }
        }
        return s;
    }

    private static boolean filled(Object v) {
        return v instanceof String && !((String) v).trim().isEmpty();
    }

    private void scan(Object node, int depth) {
        if (depth > 5) return;
        if (node instanceof JSONObject) {
            JSONObject o = (JSONObject) node;
            for (Iterator<String> it = o.keys(); it.hasNext();) {
                String k = it.next();
                Object v = o.opt(k);
                String lk = k.toLowerCase(Locale.ROOT);
                switch (lk) {
                    case "devicetypes":
                        if (v instanceof JSONArray) {
                            sawKeys = true;
                            JSONArray a = (JSONArray) v;
                            for (int i = 0; i < a.length(); i++) {
                                String t = a.optString(i, "");
                                if ("TV".equalsIgnoreCase(t)) deviceTv = true; else if ("PHONE".equalsIgnoreCase(t)) devicePhone = true;
                            }
                        }
                        break;
                    case "iconurltv": case "icontv":
                        sawKeys = true;
                        if (filled(v)) tvIcon = true;
                        break;
                    case "shortdescriptiontv": case "fulldescriptiontv": case "whatsnewtv":
                        sawKeys = true;
                        if (filled(v)) tvText = true;
                        break;
                    case "seotags": case "tags": case "markings": case "labels":
                        tags(v);
                        break;
                    case "categories":
                        if (v instanceof JSONArray) {
                            JSONArray a = (JSONArray) v;
                            for (int i = 0; i < a.length(); i++) if (CAT.matcher(a.optString(i, "").trim()).matches()) tvTag = true;
                        }
                        break;
                    default:
                }
                if (v instanceof JSONObject || v instanceof JSONArray) scan(v, depth + 1);
            }
        } else if (node instanceof JSONArray) {
            JSONArray a = (JSONArray) node;
            for (int i = 0; i < a.length(); i++) {
                Object e = a.opt(i);
                if (e instanceof JSONObject || e instanceof JSONArray) scan(e, depth + 1);
            }
        }
    }

    private void tags(Object v) {
        if (!(v instanceof JSONArray)) return;
        JSONArray a = (JSONArray) v;
        for (int i = 0; i < a.length(); i++) {
            Object e = a.opt(i);
            String t = "";
            if (e instanceof String) t = (String) e;
            else if (e instanceof JSONObject) {
                JSONObject j = (JSONObject) e;
                t = j.optString("name", "") + " " + j.optString("title", "") + " " + j.optString("code", "");
            }
            if (TAG.matcher(t).find()) tvTag = true;
        }
    }

    /** Строки для окна «Совместимость с ТВ». */
    String describe() {
        StringBuilder b = new StringBuilder();
        b.append("Итог: ").append(isTv() ? "подходит для ТВ" : phoneOnly() ? "только смартфон" : "RuStore не указывает").append('\n');
        if (devicePhone || deviceTv) b.append("Типы устройств: ").append(devicePhone ? "PHONE " : "").append(deviceTv ? "TV" : "").append('\n');
        if (tvShots + phoneShots > 0) b.append("Скриншоты: для ТВ ").append(tvShots).append(", для смартфона ").append(phoneShots).append('\n');
        if (tvIcon) b.append("Есть значок для ТВ\n");
        if (tvText) b.append("Есть описание для ТВ\n");
        if (tvTag) b.append("Есть пометка «для ТВ»\n");
        return b.toString().trim();
    }
}
