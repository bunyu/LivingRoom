package local.livingroom.tv;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.pm.PackageManager;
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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextClock;
import android.util.AtomicFile;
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
    private static final int CATALOG = 3;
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
    private Button homeTab;
    private Button appsTab;
    private Button tvTab;
    private Button categoryButton;
    private TextView heroTitle;
    private TextView heroDetail;
    private TextView resultSummary;
    private LinearLayout homePanel;
    private LinearLayout appsPanel;
    private LinearLayout tvPanel;
    private int activePanel;
    private String category;
    private List<Playlist.Channel> localChannels = java.util.Collections.emptyList();
    private List<Playlist.Channel> remoteChannels = java.util.Collections.emptyList();
    private String query = "";
    private int shown;
    private SpeechRecognizer recognizer;
    private boolean favoritesOnly;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences("living_room", MODE_PRIVATE);
        var root = new FrameLayout(this);
        root.setBackgroundColor(0xff0d1718);
        var art = new ImageView(this);
        art.setImageResource(R.drawable.hero_lake);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        var artwork = new FrameLayout.LayoutParams(-1, dp(365));
        root.addView(art, artwork);
        var shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {0xff0d1718, 0xd90d1718, 0x300d1718}));
        root.addView(shade, new FrameLayout.LayoutParams(-1, dp(365)));
        var fade = new View(this);
        fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x330d1718, 0x000d1718, 0xff0d1718}));
        root.addView(fade, new FrameLayout.LayoutParams(-1, dp(365)));

        var scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        home = column();
        home.setPadding(dp(36), dp(20), dp(36), dp(30));
        scroll.addView(home);
        root.addView(scroll);
        setContentView(root);

        var navigation = row();
        var brand = label("Living Room", 21);
        brand.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        navigation.addView(brand, new LinearLayout.LayoutParams(0, -2, 1.65f));
        homeTab = button(navigation, "Home", () -> selectPanel(0));
        appsTab = button(navigation, "Apps", () -> selectPanel(1));
        tvTab = button(navigation, "Live TV", () -> {
            selectPanel(2);
            search("");
        });
        button(navigation, "Settings", this::showSettings);
        var clock = new TextClock(this);
        clock.setTextColor(0xffe6f4ea);
        clock.setTextSize(17);
        clock.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        navigation.addView(clock, new LinearLayout.LayoutParams(dp(85), -1));

        status = label("", 14);
        status.setTextColor(0xffb5c9bf);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        home.addView(status);
        status.setVisibility(View.GONE);
        homePanel = column();
        appsPanel = column();
        tvPanel = column();
        home.addView(homePanel);
        home.addView(appsPanel);
        home.addView(tvPanel);

        var hero = column();
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(0, dp(35), 0, dp(18));
        homePanel.addView(hero, new LinearLayout.LayoutParams(-1, dp(236)));
        heroTitle = label("", 42);
        heroTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        hero.addView(heroTitle);
        heroDetail = label("", 18);
        heroDetail.setTextColor(0xffc7dad0);
        hero.addView(heroDetail);
        var heroActions = new LinearLayout(this);
        hero.addView(heroActions, new LinearLayout.LayoutParams(-1, -2));
        Button voice = button(heroActions, "Search by voice", this::voiceSearch);
        voice.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        resumeCard = button(heroActions, "", this::reopenSofa);
        updateCard();

        section(homePanel, "Continue watching");
        var resumeRow = row(homePanel);
        tile(resumeRow, "Reopen in Sofa", "Saved web page", this::reopenSofa);
        tile(resumeRow, "Last channel", "Live TV", this::lastChannel);
        tile(resumeRow, "Favorites", "Saved channels", () -> {
            selectPanel(2);
            category = null;
            favoritesOnly = true;
            showResults("");
        });
        section(homePanel, "Your apps");
        var dock = row(homePanel);
        tile(dock, "Sofa", "Web browser", () -> launchApp(SOFA, "Install Sofa TV Browser first"));
        tile(dock, "SmartTube", "Video", this::launchVideoApp);
        tile(dock, "All apps", "Installed on this TV", () -> {
            selectPanel(1);
            appsTab.requestFocus();
        });

        section(appsPanel, "Installed apps");
        buildAppGrid();

        section(tvPanel, "Live TV");
        var channelActions = row(tvPanel);
        categoryButton = button(channelActions, "Categories", this::chooseCategory);
        button(channelActions, "Search by voice", this::voiceSearch);
        button(channelActions, "Type search", () -> input("Search", query, false, this::search));
        button(channelActions, "Import catalog", this::chooseCatalog);
        resultSummary = label("", 16);
        tvPanel.addView(resultSummary);
        resultsView = column();
        tvPanel.addView(resultsView);

        selectPanel(0);
        loadCatalog(null);
        String url = settings.getString("playlist", "");
        if (!url.isEmpty()) loadPlaylist(url, false);
        voice.requestFocus();
    }

    private void selectPanel(int panel) {
        activePanel = panel;
        homePanel.setVisibility(panel == 0 ? View.VISIBLE : View.GONE);
        appsPanel.setVisibility(panel == 1 ? View.VISIBLE : View.GONE);
        tvPanel.setVisibility(panel == 2 ? View.VISIBLE : View.GONE);
        homeTab.setSelected(panel == 0);
        appsTab.setSelected(panel == 1);
        tvTab.setSelected(panel == 2);
    }

    private void showSettings() {
        String[] options = {languageLabel(), "Type search", "Save or edit Sofa page",
                "Import channel catalog", "Set HTTPS playlist URL"};
        new AlertDialog.Builder(this).setTitle("Settings").setItems(options, (dialog, selected) -> {
            switch (selected) {
                case 0 -> chooseLanguage();
                case 1 -> input("Search", query, false, this::search);
                case 2 -> editSofaPage();
                case 3 -> chooseCatalog();
                case 4 -> input("HTTPS M3U playlist", settings.getString("playlist", ""), true,
                        value -> loadPlaylist(value, true));
                default -> { }
            }
        }).show();
    }

    private void chooseLanguage() {
        int selected = settings.getString("language", "en-US").equals("vi-VN") ? 1 : 0;
        new AlertDialog.Builder(this).setTitle("Voice language")
                .setSingleChoiceItems(new String[] {"English", "Tiếng Việt"}, selected, (dialog, index) -> {
                    settings.edit().putString("language", index == 1 ? "vi-VN" : "en-US").apply();
                    dialog.dismiss();
                }).show();
    }

    private void buildAppGrid() {
        Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        var apps = new ArrayList<>(getPackageManager().queryIntentActivities(intent, 0));
        apps.removeIf(app -> getPackageName().equals(app.activityInfo.packageName));
        apps.sort(new android.content.pm.ResolveInfo.DisplayNameComparator(getPackageManager()));
        if (apps.isEmpty()) appsPanel.addView(label("No other TV apps found", 16));
        for (int i = 0; i < apps.size(); i += 4) {
            var tiles = row(appsPanel);
            for (int j = i; j < Math.min(i + 4, apps.size()); j++) {
                var app = apps.get(j);
                Button item = tile(tiles, app.loadLabel(getPackageManager()).toString(), "",
                        () -> launchApp(app.activityInfo.packageName, "Could not open this app"));
                var icon = app.loadIcon(getPackageManager());
                icon.setBounds(0, 0, dp(30), dp(30));
                item.setCompoundDrawablePadding(dp(10));
                item.setCompoundDrawablesRelative(icon, null, null, null);
            }
            for (int j = Math.min(4, apps.size() - i); j < 4; j++) {
                tiles.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
            }
        }
    }

    private void launchVideoApp() {
        for (String id : new String[] {"org.smarttube.stable", "org.smarttube.beta",
                "app.smarttube.fdroid", "app.smarttube", "com.teamsmart.videomanager.tv",
                "com.liskovsoft.smarttubetv", "com.liskovsoft.smarttubetv.beta"}) {
            if (tryLaunch(id)) return;
        }
        show("Could not find a launchable SmartTube app");
    }

    private void reopenSofa() {
        String url = settings.getString("sofa_page", "");
        if (url.isEmpty()) editSofaPage();
        else openSofa(url);
    }

    private void lastChannel() {
        String url = settings.getString("last_channel", "");
        if (url.isEmpty()) {
            selectPanel(2);
            search("");
            return;
        }
        for (var channel : channels) {
            if (channel.url().equals(url)) {
                openChannel(channel, settings.getLong("last_position", 0));
                return;
            }
        }
        openPlayer(new ArrayList<>(java.util.Collections.singletonList(url)), "", "", url,
                settings.getLong("last_position", 0));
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
        if (requestCode == CATALOG && resultCode == RESULT_OK && data != null && data.getData() != null) {
            loadCatalog(data.getData());
        }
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
        String command = spoken.toLowerCase(Locale.ROOT);
        if (command.equals("youtube") || command.equals("smarttube") || command.equals("open youtube")) {
            launchVideoApp();
        } else if (command.equals("sofa") || command.equals("open sofa")) {
            launchApp(SOFA, "Install Sofa TV Browser first");
        } else if (command.startsWith(prefix)) {
            openSofa(webSearchUrl(spoken.substring(prefix.length())));
        } else {
            search(spoken);
        }
    }

    private void chooseCatalog() {
        var request = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(request, CATALOG);
        } catch (ActivityNotFoundException ex) {
            show("This TV has no system file picker. Install a TV file picker to select your catalog.");
        }
    }

    private void loadCatalog(Uri uri) {
        network.execute(() -> {
            var stored = new AtomicFile(new java.io.File(getFilesDir(), "catalog.json"));
            try {
                byte[] source;
                if (uri != null) {
                    try (var input = getContentResolver().openInputStream(uri)) {
                        if (input == null) throw new IOException("Unable to open catalog");
                        source = ChannelCatalog.read(input);
                    }
                } else if (stored.getBaseFile().exists()) {
                    try (var input = stored.openRead()) { source = ChannelCatalog.read(input); }
                } else {
                    try (var input = getAssets().open("initial-catalog.json")) {
                        source = ChannelCatalog.read(input);
                    } catch (java.io.FileNotFoundException absent) {
                        return;
                    }
                }
                List<Playlist.Channel> parsed = ChannelCatalog.parse(source);
                if (uri != null) {
                    var output = stored.startWrite();
                    try {
                        output.write(source);
                        stored.finishWrite(output);
                    } catch (IOException ex) {
                        stored.failWrite(output);
                        throw ex;
                    }
                }
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    localChannels = parsed;
                    refreshChannels();
                    if (uri != null) {
                        selectPanel(2);
                        search("");
                        categoryButton.requestFocus();
                        show("Imported " + parsed.size() + " channels");
                    }
                });
            } catch (IOException | SecurityException ex) {
                runOnUiThread(() -> {
                    if (!isDestroyed()) show("Could not read the channel catalog");
                });
            }
        });
    }

    private void refreshChannels() {
        var combined = new ArrayList<>(localChannels);
        combined.addAll(remoteChannels);
        combined.sort(java.util.Comparator.comparing(Playlist.Channel::category, String.CASE_INSENSITIVE_ORDER));
        channels = combined;
        if (activePanel == 2) showResults(query);
    }

    private void chooseCategory() {
        var categories = new ArrayList<String>();
        categories.add("All channels");
        for (var channel : channels) {
            if (!categories.contains(channel.category())) categories.add(channel.category());
        }
        new AlertDialog.Builder(this).setTitle("Channel categories")
                .setItems(categories.toArray(new String[0]), (dialog, index) -> {
                    category = index == 0 ? null : categories.get(index);
                    favoritesOnly = false;
                    showResults("");
                }).show();
    }

    private void search(String value) {
        selectPanel(2);
        favoritesOnly = false;
        category = null;
        showResults(value);
        if (!query.isEmpty() && resultsView.getChildCount() > 0) {
            resultsView.getChildAt(0).requestFocus();
        }
    }

    private void showResults(String value) {
        query = value.trim();
        String normalized = query.toLowerCase(Locale.ROOT);
        String compact = normalized.replace(" ", "");
        var matches = new ArrayList<Playlist.Channel>();
        Set<String> favorites = settings.getStringSet("favorites", java.util.Collections.emptySet());
        for (var channel : channels) {
            if (category != null && !category.equals(channel.category())) continue;
            if (favoritesOnly && !favorites.contains(channel.url())) continue;
            String name = channel.name().toLowerCase(Locale.ROOT);
            if (name.contains(normalized) || name.replace(" ", "").contains(compact)) matches.add(channel);
        }
        results = matches;
        resultsView.removeAllViews();
        shown = 0;
        categoryButton.setText(category == null ? "Categories" : category);
        resultSummary.setText(results.size() + (favoritesOnly ? " favorite" : "")
                + (results.size() == 1 ? " channel" : " channels")
                + (query.isEmpty() ? "" : " matching “" + query + "”"));
        if (!query.isEmpty()) {
            String terms = query;
            button(resultsView, "Search the web in Sofa", () -> openSofa(webSearchUrl(terms)));
        }
        appendResults();
    }

    private void appendResults() {
        int start = shown;
        int end = Math.min(results.size(), start + PAGE_SIZE);
        for (; shown < end; shown++) {
            var channel = results.get(shown);
            if (shown == 0 || !results.get(shown - 1).category().equals(channel.category())) {
                section(resultsView, channel.category());
            }
            Set<String> favorites = settings.getStringSet("favorites", java.util.Collections.emptySet());
            var entry = button(resultsView, (favorites.contains(channel.url()) ? "★  " : "")
                    + channel.name(), () -> play(channel));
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
                for (int i = next; i < resultsView.getChildCount(); i++) {
                    if (resultsView.getChildAt(i).requestFocus()) break;
                }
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
                    remoteChannels = loaded;
                    refreshChannels();
                    show("");
                    if (save) search("");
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

    private void play(Playlist.Channel channel) {
        settings.edit().putString("last_channel", channel.url()).remove("last_position").apply();
        openChannel(channel, 0);
    }

    private void openChannel(Playlist.Channel channel, long position) {
        openPlayer(new ArrayList<>(channel.sources()), channel.userAgent(), channel.referrer(),
                channel.url(), position);
    }

    private void openPlayer(ArrayList<String> sources, String userAgent, String referrer, String channel, long position) {
        startActivity(new Intent(this, PlayerActivity.class)
                .putStringArrayListExtra("sources", sources)
                .putExtra("url", channel).putExtra("agent", userAgent).putExtra("referrer", referrer)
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
        String host = url.isEmpty() ? "" : Uri.parse(url).getHost();
        heroTitle.setText(url.isEmpty() ? "What are we watching?" : host);
        heroDetail.setText(url.isEmpty() ? "Find a channel or pick up a saved page" : "Saved page in Sofa");
        resumeCard.setText(url.isEmpty() ? "Save a Sofa page" : "Reopen in Sofa");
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

    private LinearLayout column() {
        var layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void section(LinearLayout parent, String title) {
        var heading = label(title, 23);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setPadding(0, dp(12), 0, dp(2));
        parent.addView(heading);
    }

    private Button tile(LinearLayout parent, String title, String detail, Runnable action) {
        var tile = button(parent, detail.isEmpty() ? title : title + "\n" + detail, action);
        tile.setMinHeight(dp(82));
        return tile;
    }

    private LinearLayout row() { return row(home); }

    private LinearLayout row(LinearLayout parent) {
        var row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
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
                new int[] {0xff0d1718, 0xffedf7f0}));
        var backgrounds = new StateListDrawable();
        backgrounds.addState(new int[] {android.R.attr.state_focused}, background(0xffbdf091));
        backgrounds.addState(new int[] {android.R.attr.state_selected}, background(0xff31513e));
        backgrounds.addState(new int[] {}, background(0xff233532));
        button.setBackground(backgrounds);
        button.setMinHeight(dp(44));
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
        drawable.setCornerRadius(dp(18));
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
        status.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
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
