package local.livingroom.tv;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;

public final class HomeActivity extends Activity {
    private static final String SOFA = "app.sofabrowser";
    private static final int VOICE = 1;
    private static final int MIC_PERMISSION = 2;
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final int PAGE_SIZE = 30;
    private final java.util.concurrent.ExecutorService network = Executors.newSingleThreadExecutor();
    private SharedPreferences settings;
    private List<Playlist.Channel> channels = java.util.Collections.emptyList();
    private List<Playlist.Channel> results = java.util.Collections.emptyList();
    private LinearLayout home;
    private LinearLayout resultsView;
    private TextView status;
    private Button resumeCard;
    private String query = "";
    private int shown;
    private SpeechRecognizer recognizer;
    private boolean favoritesOnly;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences("living_room", MODE_PRIVATE);
        var scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(17, 29, 45));
        home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        home.setPadding(dp(42), dp(28), dp(42), dp(28));
        scroll.addView(home);
        setContentView(scroll);

        var heading = label("Living Room", 34);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        home.addView(heading);
        var actions = row();
        Button voice = button(actions, "Search by voice", this::voiceSearch);
        button(actions, "Type search", () -> input("Search", query, false, this::search));
        var voiceLanguage = button(actions, languageLabel(), () -> {});
        voiceLanguage.setOnClickListener(v -> {
            boolean vietnamese = settings.getString("language", "en-US").equals("vi-VN");
            settings.edit().putString("language", vietnamese ? "en-US" : "vi-VN").apply();
            voiceLanguage.setText(languageLabel());
        });

        var apps = row();
        button(apps, "Open Sofa", () -> launchApp(SOFA, "Install Sofa TV Browser first"));
        button(apps, "Open SmartTube", () -> {
            if (!tryLaunch("com.liskovsoft.smarttubetv")
                    && !tryLaunch("com.liskovsoft.smarttubetv.beta")) {
                show("Install SmartTube first");
            }
        });
        var savedPage = row();
        resumeCard = button(savedPage, "", () -> {
            String url = settings.getString("sofa_page", "");
            if (url.isEmpty()) editSofaPage();
            else openSofa(url);
        });
        button(savedPage, "Edit saved Sofa page", this::editSofaPage);
        updateCard();

        var playlist = row();
        button(playlist, "Set playlist URL", () -> input("HTTPS M3U playlist",
                settings.getString("playlist", ""), true, value -> loadPlaylist(value, true)));
        button(playlist, "All channels", () -> search(""));
        button(playlist, "Favorites", () -> {
            favoritesOnly = true;
            showResults("");
        });
        button(playlist, "Last channel", () -> {
            String url = settings.getString("last_channel", "");
            if (url.isEmpty()) show("Play a channel first");
            else openPlayer(url, settings.getLong("last_position", 0));
        });
        status = label("", 17);
        home.addView(status);
        resultsView = new LinearLayout(this);
        resultsView.setOrientation(LinearLayout.VERTICAL);
        home.addView(resultsView);

        String url = settings.getString("playlist", "");
        if (url.isEmpty()) show("Add an HTTPS M3U playlist to search your channels");
        else loadPlaylist(url, false);
        voice.requestFocus();
    }

    private String languageLabel() {
        return settings.getString("language", "en-US").equals("vi-VN") ? "Voice: Tiếng Việt" : "Voice: English";
    }

    private Intent voiceIntent() {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, settings.getString("language", "en-US"))
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a channel or search term");
    }

    private void voiceSearch() {
        if (recognizer != null) {
            stopVoice();
            show("Voice search canceled");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            externalVoiceSearch();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, MIC_PERMISSION);
            return;
        }
        startListening();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (code != MIC_PERMISSION) return;
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) startListening();
        else show("Allow microphone access for voice search, or choose Type search");
    }

    private void startListening() {
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) { show("Listening…"); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rms) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() { show("Recognizing speech…"); }
            @Override public void onError(int error) {
                if (recognizer == null) return;
                stopVoice();
                if (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    externalVoiceSearch();
                } else {
                    show("No voice result. Try again or choose Type search");
                }
            }
            @Override public void onResults(Bundle data) {
                if (recognizer == null) return;
                stopVoice();
                handleSpeech(data.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION));
            }
            @Override public void onPartialResults(Bundle data) {}
            @Override public void onEvent(int type, Bundle params) {}
        });
        show("Starting microphone…");
        recognizer.startListening(voiceIntent());
    }

    private void stopVoice() {
        if (recognizer == null) return;
        SpeechRecognizer listening = recognizer;
        recognizer = null;
        listening.destroy();
    }

    private void externalVoiceSearch() {
        try {
            startActivityForResult(voiceIntent(), VOICE);
        } catch (ActivityNotFoundException | SecurityException ex) {
            show("Speech recognition is unavailable on this device");
            input("Type search", query, false, this::search);
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VOICE && resultCode == RESULT_OK && data != null) {
            handleSpeech(data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS));
        }
    }

    private void handleSpeech(List<String> matches) {
        if (matches == null || matches.isEmpty()) {
            show("No voice result. Try again or choose Type search");
            return;
        }
        String spoken = matches.get(0).trim();
        String prefix = "search sofa for ";
        if (spoken.toLowerCase(Locale.ROOT).startsWith(prefix)) {
            openSofa(webSearchUrl(spoken.substring(prefix.length())));
        } else {
            search(spoken);
        }
    }

    private void search(String value) {
        favoritesOnly = false;
        showResults(value);
    }

    private void showResults(String value) {
        query = value.trim();
        String normalized = query.toLowerCase(Locale.ROOT);
        var matches = new ArrayList<Playlist.Channel>();
        Set<String> favorites = settings.getStringSet("favorites", java.util.Collections.emptySet());
        for (var channel : channels) {
            if (favoritesOnly && !favorites.contains(channel.url())) continue;
            String name = channel.name().toLowerCase(Locale.ROOT);
            if (name.contains(normalized) || name.replace(" ", "").contains(normalized.replace(" ", ""))) {
                matches.add(channel);
            }
        }
        results = matches;
        resultsView.removeAllViews();
        shown = 0;
        show(results.size() + (favoritesOnly ? " favorite" : "") + (results.size() == 1 ? " channel" : " channels")
                + (query.isEmpty() ? "" : " matching “" + query + "”"));
        Button webSearch = null;
        if (!query.isEmpty()) {
            webSearch = button(resultsView, "Search the web in Sofa", () ->
                    openSofa(webSearchUrl(query)));
        }
        appendResults();
        if (!query.isEmpty()) {
            View first = results.isEmpty() ? webSearch : resultsView.getChildAt(1);
            if (first != null) first.requestFocus();
        }
    }

    private void appendResults() {
        int start = shown;
        int end = Math.min(results.size(), start + PAGE_SIZE);
        for (; shown < end; shown++) {
            var channel = results.get(shown);
            Set<String> favorites = settings.getStringSet("favorites", java.util.Collections.emptySet());
            var entry = button(resultsView, (favorites.contains(channel.url()) ? "★  " : "")
                    + channel.name(), () -> play(channel.url()));
            entry.setOnLongClickListener(view -> {
                var updated = new HashSet<>(settings.getStringSet("favorites", java.util.Collections.emptySet()));
                boolean added = updated.add(channel.url());
                if (!added) updated.remove(channel.url());
                settings.edit().putStringSet("favorites", updated).apply();
                if (favoritesOnly) showResults(query);
                else entry.setText((added ? "★  " : "") + channel.name());
                show(added ? "Added to favorites" : "Removed from favorites");
                return true;
            });
        }
        if (shown < results.size()) {
            var more = button(resultsView, "Show more channels", () -> {
                int next = resultsView.getChildCount() - 1;
                resultsView.removeViewAt(next);
                appendResults();
                resultsView.getChildAt(next).requestFocus();
            });
            more.setContentDescription("Show the next " + Math.min(PAGE_SIZE, results.size() - end) + " channels");
        }
    }

    private void loadPlaylist(String url, boolean save) {
        if (!Playlist.isHttps(url)) {
            show("Enter a valid HTTPS playlist URL");
            return;
        }
        show("Loading playlist…");
        network.execute(() -> {
            try {
                List<Playlist.Channel> loaded = download(url);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (save) settings.edit().putString("playlist", url).apply();
                    channels = loaded;
                    search(query);
                });
            } catch (IOException | IllegalArgumentException ex) {
                runOnUiThread(() -> {
                    if (!isDestroyed()) show("Could not load playlist. Check the URL and confirm it contains HTTPS channels.");
                });
            }
        });
    }

    private List<Playlist.Channel> download(String url) throws IOException {
        var connection = (HttpsURLConnection) URI.create(url).toURL().openConnection();
        connection.setConnectTimeout(8_000);
        connection.setReadTimeout(8_000);
        try (var stream = connection.getInputStream()) {
            var buffer = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = stream.read(chunk)) != -1) {
                if (buffer.size() + read > MAX_BYTES) throw new IOException("Playlist is too large");
                buffer.write(chunk, 0, read);
            }
            byte[] data = buffer.toByteArray();
            try (var reader = new InputStreamReader(new ByteArrayInputStream(data), StandardCharsets.UTF_8)) {
                return Playlist.parse(reader, URI.create(connection.getURL().toString()));
            }
        } finally {
            connection.disconnect();
        }
    }

    private void play(String url) {
        settings.edit().putString("last_channel", url).remove("last_position").apply();
        openPlayer(url, 0);
    }

    private void openPlayer(String url, long position) {
        startActivity(new Intent(this, PlayerActivity.class).putExtra("url", url)
                .putExtra("position", position));
    }

    private String webSearchUrl(String terms) {
        return "https://www.google.com/search?q=" + Uri.encode(terms);
    }

    private void editSofaPage() {
        input("Saved Sofa page URL", settings.getString("sofa_page", ""), true, url -> {
            if (!url.isEmpty() && !Playlist.isHttps(url)) {
                show("Enter an HTTPS page URL or leave it empty to clear the card");
                return;
            }
            settings.edit().putString("sofa_page", url).apply();
            updateCard();
            resumeCard.requestFocus();
        });
    }

    private void updateCard() {
        String url = settings.getString("sofa_page", "");
        resumeCard.setText(url.isEmpty() ? "Save a Sofa page" : "Reopen in Sofa · " + Uri.parse(url).getHost());
    }

    private void openSofa(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(SOFA));
        } catch (ActivityNotFoundException ex) {
            show("Install Sofa TV Browser to open this page");
        }
    }

    private boolean tryLaunch(String packageId) {
        Intent launch = getPackageManager().getLeanbackLaunchIntentForPackage(packageId);
        if (launch == null) launch = getPackageManager().getLaunchIntentForPackage(packageId);
        if (launch == null) return false;
        try {
            startActivity(launch);
            return true;
        } catch (ActivityNotFoundException ex) {
            return false;
        }
    }

    private void launchApp(String packageId, String message) {
        if (!tryLaunch(packageId)) show(message);
    }

    private void input(String title, String value, boolean url, Consumer<String> onSave) {
        var edit = new EditText(this);
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | (url ? InputType.TYPE_TEXT_VARIATION_URI : 0));
        edit.setText(value);
        edit.setSelection(edit.length());
        var dialog = new AlertDialog.Builder(this).setTitle(title).setView(edit)
                .setPositiveButton("OK", (d, which) -> onSave.accept(edit.getText().toString().trim()))
                .setNegativeButton("Cancel", null).create();
        dialog.show();
        edit.requestFocus();
    }

    private LinearLayout row() {
        var row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        home.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private Button button(LinearLayout parent, String text, Runnable action) {
        var button = new Button(this);
        button.setAllCaps(false);
        button.setText(text);
        button.setTextSize(17);
        button.setMaxLines(2);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        button.setPadding(dp(16), dp(8), dp(16), dp(8));
        button.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}},
                new int[] {0xff111d2d, 0xffeff6ff}));
        var backgrounds = new StateListDrawable();
        backgrounds.addState(new int[] {android.R.attr.state_focused}, background(0xff73e0c1));
        backgrounds.addState(new int[] {}, background(0xff263a51));
        button.setBackground(backgrounds);
        button.setMinHeight(dp(52));
        boolean horizontal = parent.getOrientation() == LinearLayout.HORIZONTAL;
        var params = new LinearLayout.LayoutParams(horizontal ? 0 : -1, -2, horizontal ? 1 : 0);
        params.setMargins(0, dp(7), dp(8), 0);
        parent.addView(button, params);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private GradientDrawable background(int color) {
        var drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(10));
        return drawable;
    }

    private TextView label(String value, int size) {
        var label = new TextView(this);
        label.setText(value);
        label.setTextColor(0xffeff6ff);
        label.setTextSize(size);
        label.setPadding(0, dp(8), 0, dp(8));
        return label;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void show(String message) {
        status.setText(message);
    }

    @Override protected void onStop() {
        stopVoice();
        super.onStop();
    }

    @Override protected void onDestroy() {
        network.shutdownNow();
        super.onDestroy();
    }
}
