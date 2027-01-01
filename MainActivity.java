package vn.karaoke.box;
import android.app.Activity;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.view.KeyEvent;
import android.widget.Toast;
import java.util.ArrayList;
import org.json.JSONObject;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.*;

public class MainActivity extends Activity {
  private Server server; private WebView web;
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    web = new WebView(this);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setMediaPlaybackRequiresUserGesture(false);
    web.setWebChromeClient(new WebChromeClient());
    web.setWebViewClient(new WebViewClient());
    web.addJavascriptInterface(this, "App");
    setContentView(web);
    try { server = new Server(this); server.start(); web.loadUrl("http://localhost:8080/tv.html"); }
    catch (Exception e) { web.loadData("Cannot start server: port 8080", "text/plain", "utf-8"); }
  }
  @JavascriptInterface public void voice() {
    runOnUiThread(() -> {
      try {
        startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
          .putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói tên bài hát hoặc ca sĩ"), 1);
      } catch (Exception e) {
        Toast.makeText(this, "Box không hỗ trợ tìm bằng giọng nói", Toast.LENGTH_LONG).show();
        find("");
      }
    });
  }
  private void find(String q) { web.evaluateJavascript("find(" + JSONObject.quote(q) + ")", null); }
  @Override protected void onActivityResult(int req, int res, Intent data) {
    ArrayList<String> r = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
    find(res == RESULT_OK && r != null && !r.isEmpty() ? r.get(0) : "");
  }
  @Override public boolean dispatchKeyEvent(KeyEvent e) {
    String k;
    switch (e.getKeyCode()) {
      case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_SEARCH: k = "ok"; break;
      case KeyEvent.KEYCODE_DPAD_UP: k = "up"; break;
      case KeyEvent.KEYCODE_DPAD_DOWN: k = "down"; break;
      case KeyEvent.KEYCODE_DPAD_RIGHT: k = "right"; break;
      case KeyEvent.KEYCODE_BACK: k = "back"; break;
      default: return super.dispatchKeyEvent(e);
    }
    if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
      web.evaluateJavascript("key('" + k + "')", v -> { if (k.equals("back") && !"true".equals(v)) finish(); });
    return true;
  }
  @Override protected void onDestroy() { if (server != null) server.stop(); web.destroy(); super.onDestroy(); }
}
