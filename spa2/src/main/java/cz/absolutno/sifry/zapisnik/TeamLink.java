package cz.absolutno.sifry.zapisnik;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.Locale;

/**
 * The link to a team game: the address of the server and the secret. Its form is {@code absolutno://tym?s=<server>#<secret>}
 * (it opens the app, also from the camera after the QR code is scanned); {@code https://<server>/tym#<secret>} is accepted
 * too. Whoever has the link is in the team.
 */
final class TeamLink {

    static final String SCHEME = "absolutno";
    static final String HOST = "tym";

    /** The address of the server without a slash at the end. */
    final String server;
    final byte[] secret;

    TeamLink(String server, byte[] secret) {
        this.server = server;
        this.secret = secret;
    }

    /** The link from a text (pasted, or the address the app was opened with): the first word that is a valid link; null when there is none. */
    static TeamLink parse(String text) {
        if (text == null)
            return null;
        for (String word : text.trim().split("\\s+")) {
            TeamLink link = parseWord(word);
            if (link != null)
                return link;
        }
        return null;
    }

    private static TeamLink parseWord(String word) {
        try {
            URI uri = new URI(word);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (uri.getRawFragment() == null)
                return null;
            byte[] secret = Base64Text.decodeUrl(uri.getRawFragment());
            String server = null;
            if (scheme.equals(SCHEME) && HOST.equalsIgnoreCase(uri.getHost())) {
                String query = uri.getQuery();
                for (String item : query == null ? new String[0] : query.split("&"))
                    if (server == null && item.startsWith("s="))
                        server = item.substring(2);
            } else if (isHttp(scheme) && uri.getPath() != null && uri.getPath().endsWith("/" + HOST)) {
                server = new URI(scheme, null, uri.getHost(), uri.getPort(),
                        uri.getPath().substring(0, uri.getPath().length() - HOST.length() - 1), null, null).toString();
            }
            return secret.length == TeamKeys.SECRET_BYTES && normal(server) != null ? new TeamLink(trimSlash(server), secret) : null;
        } catch (URISyntaxException | IOException e) {
            return null;
        }
    }

    private static boolean isHttp(String scheme) {
        return scheme.equals("https") || scheme.equals("http");
    }

    private static String trimSlash(String s) {
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '/')
            end--;
        return s.substring(0, end);
    }

    /** The address of a server in the form for comparing (the scheme, the host without regard to the case, the port and the path); null when it is not one. */
    private static String normal(String server) {
        if (server == null)
            return null;
        try {
            URI uri = new URI(server);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!isHttp(scheme) || uri.getHost() == null || uri.getUserInfo() != null)
                return null;
            int port = uri.getPort() >= 0 ? uri.getPort() : scheme.equals("https") ? 443 : 80;
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            return scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT) + ":" + port + trimSlash(path);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    static boolean sameServer(String a, String b) {
        String x = normal(a);
        return x != null && x.equals(normal(b));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TeamLink && sameServer(server, ((TeamLink) o).server) && Arrays.equals(secret, ((TeamLink) o).secret);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(secret);
    }

    /** The link as a text; it holds the secret, so it must not get into any log. */
    @Override
    public String toString() {
        return SCHEME + "://" + HOST + "?s=" + server + "#" + Base64Text.encodeUrl(secret);
    }
}
