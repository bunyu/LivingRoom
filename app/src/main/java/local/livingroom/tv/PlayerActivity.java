package local.livingroom.tv;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.util.ArrayList;
import java.util.Collections;
import android.os.Bundle;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

public final class PlayerActivity extends Activity {
    private ExoPlayer player;
    private PlayerView view;
    private long position;
    private boolean playing = true;
    private ArrayList<String> sources;
    private int sourceIndex;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            position = state.getLong("position");
            playing = state.getBoolean("playing", true);
            sourceIndex = state.getInt("sourceIndex");
        } else {
            position = getIntent().getLongExtra("position", 0);
        }
        view = new PlayerView(this);
        view.setKeepScreenOn(true);
        view.setFocusableInTouchMode(true);
        setContentView(view);
        view.requestFocus();
    }

    @Override protected void onStart() {
        super.onStart();
        sources = getIntent().getStringArrayListExtra("sources");
        if (sources == null || sources.isEmpty()) {
            finish();
            return;
        }
        var http = new DefaultHttpDataSource.Factory();
        String agent = getIntent().getStringExtra("agent");
        String referrer = getIntent().getStringExtra("referrer");
        if (agent != null && !agent.isEmpty()) http.setUserAgent(agent);
        if (referrer != null && !referrer.isEmpty()) {
            http.setDefaultRequestProperties(Collections.singletonMap("Referer", referrer));
        }
        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .build();
        view.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override public void onPlayerError(PlaybackException error) {
                sourceIndex++;
                position = 0;
                playSource();
            }
        });
        playSource();
    }

    private void playSource() {
        while (sourceIndex < sources.size()) {
            String url = sources.get(sourceIndex);
            if (!Playlist.isWebUrl(url, true)) {
                sourceIndex++;
                continue;
            }
            if (isChannelPage(url)) {
                if (sourceIndex + 1 < sources.size()) {
                    sourceIndex++;
                    continue;
                }
                openPage(url);
                return;
            }
            player.setMediaItem(MediaItem.fromUri(url), position > 0 ? position : androidx.media3.common.C.TIME_UNSET);
            player.prepare();
            player.setPlayWhenReady(playing);
            return;
        }
        for (String url : sources) {
            if (isChannelPage(url)) {
                openPage(url);
                return;
            }
        }
        Toast.makeText(this, "This channel could not be played", Toast.LENGTH_LONG).show();
        finish();
    }

    private boolean isChannelPage(String url) {
        Uri uri = Uri.parse(url);
        return ("vtvgo.vn".equalsIgnoreCase(uri.getHost()) && uri.getPath() != null
                && uri.getPath().startsWith("/channel/"))
                || ("vtv.vn".equalsIgnoreCase(uri.getHost()) && uri.getPath() != null
                && uri.getPath().startsWith("/truyen-hinh-truc-tuyen/"));
    }

    private void openPage(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("app.sofabrowser"));
        } catch (ActivityNotFoundException ex) {
            Toast.makeText(this, "Install Sofa to open this channel’s website", Toast.LENGTH_LONG).show();
        }
        finish();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        capturePosition();
        state.putLong("position", position);
        state.putInt("sourceIndex", sourceIndex);
        state.putBoolean("playing", playing);
        super.onSaveInstanceState(state);
    }

    @Override protected void onStop() {
        super.onStop();
        if (player != null) {
            capturePosition();
            String url = getIntent().getStringExtra("url");
            if (url != null && url.equals(getSharedPreferences("living_room", MODE_PRIVATE)
                    .getString("last_channel", "")) && player.getCurrentTimeline().getWindowCount() > 0) {
                getSharedPreferences("living_room", MODE_PRIVATE).edit()
                        .putLong("last_position", position).apply();
            }
            view.setPlayer(null);
            player.release();
            player = null;
        }
    }

    private void capturePosition() {
        if (player != null) {
            position = player.isCurrentMediaItemLive() ? 0 : player.getCurrentPosition();
            playing = player.getPlayWhenReady();
        }
    }
}
