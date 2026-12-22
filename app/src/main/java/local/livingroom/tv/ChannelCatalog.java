package local.livingroom.tv;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class ChannelCatalog {
    private static final int MAX_BYTES = 8 * 1024 * 1024;

    static byte[] read(InputStream source) throws IOException {
        var buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int length;
        while ((length = source.read(chunk)) != -1) {
            if (buffer.size() + length > MAX_BYTES) throw new IOException("Catalog is too large");
            buffer.write(chunk, 0, length);
        }
        return buffer.toByteArray();
    }

    static List<Playlist.Channel> parse(byte[] file) throws IOException {
        var channels = new ArrayList<Playlist.Channel>();
        try {
            var playlists = new JSONObject(new String(file, StandardCharsets.UTF_8)).getJSONArray("playlists");
            for (int i = 0; i < playlists.length(); i++) {
                String m3u = playlists.getJSONObject(i).getString("m3u");
                channels.addAll(Playlist.parse(new StringReader(m3u), null, true));
            }
        } catch (JSONException ex) {
            throw new IOException("Expected a JSON catalog with M3U playlists", ex);
        }
        if (channels.isEmpty()) throw new IOException("No channels found");
        return channels;
    }
}
