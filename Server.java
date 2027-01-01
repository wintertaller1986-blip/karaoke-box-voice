package vn.karaoke.box;
import android.content.*;
import fi.iki.elonen.NanoHTTPD;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

public class Server extends NanoHTTPD {
  private final Context ctx; private final SharedPreferences prefs; private JSONObject s;
  Server(Context c) throws JSONException {
    super(8080); ctx = c; prefs = c.getSharedPreferences("k", 0);
    s = new JSONObject(prefs.getString("s", "{\"current\":null,\"queue\":[],\"fav\":[],\"history\":[]}"));
  }
  private static String ip() {
    try {
      for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
        for (InetAddress a : Collections.list(n.getInetAddresses()))
          if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
    } catch (Exception ignored) {}
    return "localhost";
  }
  @Override public Response serve(IHTTPSession r) {
    try {
      String u = r.getUri(); Map<String,String> p = r.getParms();
      if (u.equals("/api/state")) return json(state());
      if (u.equals("/api/cmd")) { cmd(p); return json(state()); }
      if (u.equals("/api/search")) return json(search(p.get("q")));
      String f = u.equals("/") ? "phone.html" : u.substring(1);
      return newChunkedResponse(Response.Status.OK, "text/html; charset=utf-8", ctx.getAssets().open(f));
    } catch (Exception e) { return json("{\"error\":\"Lỗi kết nối, hãy thử lại\"}"); }
  }
  private Response json(String t) { return newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", t); }
  private synchronized String state() throws JSONException {
    return new JSONObject(s.toString()).put("url", "http://" + ip() + ":8080").put("hasKey", prefs.contains("key")).toString();
  }
  private static JSONArray without(JSONArray a, String key, String val) throws JSONException {
    JSONArray o = new JSONArray();
    for (int i = 0; i < a.length(); i++) if (!a.getJSONObject(i).optString(key).equals(val)) o.put(a.get(i));
    return o;
  }
  private static JSONArray front(JSONObject x, JSONArray a) {
    JSONArray o = new JSONArray().put(x);
    for (int i = 0; i < a.length() && i < 99; i++) o.put(a.opt(i));
    return o;
  }
  private void next() throws JSONException {
    JSONArray q = s.getJSONArray("queue");
    Object n = q.length() > 0 ? q.remove(0) : JSONObject.NULL;
    s.put("current", n);
    if (n instanceof JSONObject) {
      JSONObject x = (JSONObject) n;
      s.put("history", front(x, without(s.getJSONArray("history"), "id", x.getString("id"))));
    }
  }
  private synchronized void cmd(Map<String,String> p) throws JSONException {
    String a = p.get("a"), id = p.get("id"), uid = p.get("uid");
    JSONObject cur = s.optJSONObject("current");
    if (a.equals("key")) { prefs.edit().putString("key", p.get("v").trim()).apply(); return; }
    if (a.equals("add") || a.equals("top") || a.equals("fav")) {
      JSONObject x = new JSONObject().put("id", id).put("t", p.get("t")).put("uid", UUID.randomUUID().toString());
      if (a.equals("fav")) {
        JSONArray f = s.getJSONArray("fav"), g = without(f, "id", id);
        s.put("fav", g.length() < f.length() ? g : front(x, f));
      } else {
        if (a.equals("top")) s.put("queue", front(x, s.getJSONArray("queue")));
        else s.getJSONArray("queue").put(x);
        if (cur == null) next();
      }
    }
    if (a.equals("up")) {
      JSONArray q = s.getJSONArray("queue");
      for (int i = 0; i < q.length(); i++) if (q.getJSONObject(i).getString("uid").equals(uid)) {
        JSONObject x = q.getJSONObject(i); s.put("queue", front(x, without(q, "uid", uid))); break;
      }
    }
    if (a.equals("remove")) s.put("queue", without(s.getJSONArray("queue"), "uid", uid));
    // uid check: a song is only skipped once even if two devices ask
    if (a.equals("next") && cur != null && cur.getString("uid").equals(uid)) next();
    prefs.edit().putString("s", s.toString()).apply();
  }
  private String search(String q) throws Exception {
    String key = prefs.getString("key", "");
    URL url = new URL("https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&videoEmbeddable=true&maxResults=20&q="
      + URLEncoder.encode(q + " karaoke", "UTF-8") + "&key=" + URLEncoder.encode(key, "UTF-8"));
    HttpURLConnection c = (HttpURLConnection) url.openConnection();
    c.setConnectTimeout(8000); c.setReadTimeout(8000);
    if (c.getResponseCode() != 200) return "{\"error\":\"YouTube từ chối: kiểm tra khóa API hoặc đã hết lượt tìm hôm nay\"}";
    try (InputStream in = c.getInputStream(); Scanner sc = new Scanner(in, "UTF-8")) { return sc.useDelimiter("\\A").next(); }
  }
}
