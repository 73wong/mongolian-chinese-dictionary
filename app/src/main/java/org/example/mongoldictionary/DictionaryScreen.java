package org.example.mongoldictionary;

import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** Common context and display helpers for the dictionary screens. */
abstract class DictionaryScreen {
    final MainActivity host;

    DictionaryScreen(MainActivity host) { this.host = host; }

    int dp(int n) { return UiTheme.dp(host, n); }
    String tr(String text) { return UiText.get(host, text); }
    String field(JSONObject e, String name) { return host.field(e, name); }
    String key(JSONObject e) { return host.key(e); }
}
