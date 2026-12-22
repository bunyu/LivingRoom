package local.livingroom.tv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

final class Playlist {
    record Channel(String name, String url) {}

    static boolean isHttps(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    static List<Channel> parse(Reader source, URI base) throws IOException {
        var channels = new ArrayList<Channel>();
        var input = new BufferedReader(source);
        String title = null;
        String line;
        int lines = 0;
        while ((line = input.readLine()) != null) {
            if (++lines > 100_000) throw new IOException("Playlist is too large");
            line = line.trim();
            if (line.startsWith("#EXT-X-")) throw new IOException("Use an IPTV playlist, not a single HLS stream");
            if (line.startsWith("#EXTINF:")) {
                title = null;
                boolean quoted = false;
                for (int i = 8; i < line.length(); i++) {
                    if (line.charAt(i) == '"') quoted = !quoted;
                    if (line.charAt(i) == ',' && !quoted) {
                        title = line.substring(i + 1).trim();
                        break;
                    }
                }
            } else if (!line.isEmpty() && !line.startsWith("#") && !line.startsWith("\uFEFF#")) {
                try {
                    String url = base.resolve(line).toString();
                    if (isHttps(url)) channels.add(new Channel(title == null || title.isEmpty()
                            ? "Channel " + (channels.size() + 1) : title, url));
                } catch (IllegalArgumentException ignored) {
                    // A malformed entry should not hide the rest of the playlist.
                }
                title = null;
            }
        }
        if (channels.isEmpty()) throw new IOException("No HTTPS channels found");
        return channels;
    }
}
