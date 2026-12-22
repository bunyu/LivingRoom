package local.livingroom.tv;

import android.app.Activity;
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

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            position = state.getLong("position");
            playing = state.getBoolean("playing", true);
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
        player = new ExoPlayer.Builder(this).build();
        view.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override public void onPlayerError(PlaybackException error) {
                Toast.makeText(PlayerActivity.this, "This stream could not be played", Toast.LENGTH_LONG).show();
                finish();
            }
        });
        String url = getIntent().getStringExtra("url");
        if (url == null || !Playlist.isHttps(url)) {
            finish();
            return;
        }
        player.setMediaItem(MediaItem.fromUri(url), position > 0 ? position : androidx.media3.common.C.TIME_UNSET);
        player.prepare();
        player.setPlayWhenReady(playing);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        capturePosition();
        state.putLong("position", position);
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
