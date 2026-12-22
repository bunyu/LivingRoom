package local.livingroom.tv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

final class Playlist {
    record Channel(String name, String category, List<String> sources, String userAgent, String referrer) {
        String url() { return sources.get(0); }
    }

    private static final java.util.regex.Pattern GROUP =
            java.util.regex.Pattern.compile("group-title=\"([^\"]*)\"");

    static boolean isHttps(String value) { return isWebUrl(value, false); }

    static boolean isWebUrl(String value, boolean allowHttp) {
        try {
            URI uri = URI.create(value);
            return ("https".equalsIgnoreCase(uri.getScheme()) || allowHttp && "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null
                    && uri.getUserInfo() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    static List<Channel> parse(Reader source, URI base) throws IOException {
        return parse(source, base, false);
    }

    static List<Channel> parse(Reader source, URI base, boolean allowHttp) throws IOException {
        var channels = new ArrayList<Channel>();
        var input = new BufferedReader(source);
        String title = null;
        String category = "Other";
        String agent = "";
        String referrer = "";
        String line;
        int lines = 0;
        while ((line = input.readLine()) != null) {
            if (++lines > 100_000) throw new IOException("Playlist is too large");
            line = line.trim();
            if (line.startsWith("#EXT-X-")) throw new IOException("Use an IPTV playlist, not a single HLS stream");
            if (line.startsWith("#EXTINF:")) {
                title = null;
                category = "Other";
                agent = "";
                referrer = "";
                var group = GROUP.matcher(line);
                if (group.find() && !group.group(1).trim().isEmpty()) category = group.group(1).trim();
                boolean quoted = false;
                for (int i = 8; i < line.length(); i++) {
                    if (line.charAt(i) == '"') quoted = !quoted;
                    if (line.charAt(i) == ',' && !quoted) {
                        title = line.substring(i + 1).trim();
                        break;
                    }
                }
            } else if (line.startsWith("#EXTVLCOPT:http-user-agent=")) {
                agent = line.substring(line.indexOf('=') + 1).trim();
            } else if (line.startsWith("#EXTVLCOPT:http-referrer=")) {
                referrer = line.substring(line.indexOf('=') + 1).trim();
            } else if (!line.isEmpty() && !line.startsWith("#") && !line.startsWith("\uFEFF#")) {
                var sources = new ArrayList<String>();
                for (String candidate : line.split("\\s+\\|\\s+")) {
                    try {
                        String url = base == null ? candidate.trim() : base.resolve(candidate.trim()).toString();
                        if (isWebUrl(url, allowHttp)) sources.add(url);
                    } catch (IllegalArgumentException ignored) {
                        // An invalid source should not hide the rest of the catalog.
                    }
                }
                if (!sources.isEmpty()) channels.add(new Channel(title == null || title.isEmpty()
                        ? "Channel " + (channels.size() + 1) : title, category, sources, agent, referrer));
                title = null;
                category = "Other";
                agent = "";
                referrer = "";
            }
        }
        if (channels.isEmpty()) throw new IOException("No supported channel URLs found");
        return channels;
    }
}
